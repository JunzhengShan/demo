package com.rescue.service;

import com.rescue.common.Problem;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Component
public class ControlledFiles {
    public enum Area { PHOTO, MEDICAL, ADOPTION, DONATION }
    public record Stored(String key,String name,String contentType,long size) {}
    public record Download(byte[] bytes,String name,String contentType) {}
    private static final long MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 8_000_000;
    private final Path root;

    public ControlledFiles(@Value("${rescue.upload-root}") String path) {
        root = Path.of(path).toAbsolutePath().normalize();
    }

    public Stored store(Area area,MultipartFile file) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("File writes require a database transaction");
        }
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) throw Problem.invalid("每份图片须为 1 字节至 5 MiB");
        String name = displayName(file.getOriginalFilename());
        String extension = extension(name);
        Path stage = null;
        try {
            byte[] original = file.getBytes();
            if (original.length > MAX_BYTES) throw Problem.invalid("图片超过 5 MiB");
            BufferedImage picture = decode(original,extension);
            Path folder = areaPath(area,true);
            stage = Files.createTempFile(folder,".upload-",".tmp");
            if (!ImageIO.write(picture,extension,stage.toFile()) || Files.size(stage) > MAX_BYTES) {
                throw Problem.invalid("处理后的图片超出限制");
            }
            long size = Files.size(stage);
            String filename = UUID.randomUUID().toString().replace("-","") + "." + extension;
            Path target = folder.resolve(filename);
            try {
                Files.move(stage,target,StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(stage,target);
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) discard(target);
                }
            });
            return new Stored(area.name().toLowerCase(Locale.ROOT)+"/"+filename,name,mime(extension),size);
        } catch (IOException failure) {
            throw new Problem(HttpStatus.SERVICE_UNAVAILABLE,"UPLOAD_UNAVAILABLE","无法保存图片，请稍后重试");
        } finally {
            if (stage != null) discard(stage);
        }
    }

    public void requireStored(Area area,String key) {
        try {
            existing(area,key);
        } catch (IOException invalid) {
            throw Problem.conflict("已有附件缺失或不符合受控存储规则");
        }
    }

    public Download open(Area area,String key,String name) {
        try {
            Path path = existing(area,key);
            try (var stream = Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = stream.readNBytes((int)MAX_BYTES+1);
                if (bytes.length == 0 || bytes.length > MAX_BYTES) throw new IOException("Invalid length");
                return new Download(bytes,displayName(name),mime(extension(key)));
            }
        } catch (IOException | Problem failure) {
            throw Problem.missing("文件无权访问或已不存在");
        }
    }

    private Path existing(Area area,String key) throws IOException {
        String prefix = area.name().toLowerCase(Locale.ROOT) + "/";
        if (key == null || !key.startsWith(prefix) || !key.substring(prefix.length()).matches("[a-f0-9]{32}\\.(png|jpg)")) {
            throw new IOException("Invalid storage key");
        }
        Path folder = areaPath(area,false);
        Path file = folder.resolve(key.substring(prefix.length()));
        if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || !file.toRealPath().getParent().equals(folder)
                || Files.size(file) > MAX_BYTES) throw new IOException("Invalid stored file");
        return file;
    }

    private Path areaPath(Area area,boolean create) throws IOException {
        if (create) Files.createDirectories(root);
        if (!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS) || !root.toRealPath().equals(root)) {
            throw new IOException("Invalid storage root");
        }
        Path folder = root.resolve(area.name().toLowerCase(Locale.ROOT));
        if (create) Files.createDirectories(folder);
        if (!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS) || !folder.toRealPath().equals(folder)) {
            throw new IOException("Invalid storage folder");
        }
        return folder;
    }

    private static BufferedImage decode(byte[] bytes,String extension) {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw Problem.invalid("无法识别图片内容");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw Problem.invalid("无法识别图片内容");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(extension.equals("jpg") ? format.equals("jpeg") || format.equals("jpg") : format.equals("png"))) {
                    throw Problem.invalid("图片扩展名与实际内容不一致");
                }
                reader.setInput(input,true,true);
                long width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 6000 || height > 6000 || width*height > MAX_PIXELS) {
                    throw Problem.invalid("图片像素超出限制");
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null) throw Problem.invalid("无法解析图片");
                int type = extension.equals("jpg") ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
                BufferedImage clean = new BufferedImage((int)width,(int)height,type);
                var drawing = clean.createGraphics();
                try {
                    if (type == BufferedImage.TYPE_INT_RGB) {
                        drawing.setColor(Color.WHITE);
                        drawing.fillRect(0,0,(int)width,(int)height);
                    }
                    drawing.drawImage(decoded,0,0,null);
                } finally {
                    drawing.dispose();
                }
                return clean;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw Problem.invalid("图片内容不完整或无效");
        }
    }

    private static String displayName(String original) {
        String name = original == null ? "" : Normalizer.normalize(original,Normalizer.Form.NFC).strip();
        if (name.length() > 120 || name.isEmpty() || name.startsWith(".") || name.contains("..")
                || name.codePoints().anyMatch(c -> c < 32 || c == 127 || "/\\:<>|\"?*".indexOf(c) >= 0)) {
            throw Problem.invalid("图片文件名无效");
        }
        return name;
    }

    private static String extension(String name) {
        String suffix = name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        return switch (suffix) {
            case "png" -> "png";
            case "jpg","jpeg" -> "jpg";
            default -> throw Problem.invalid("只接受 PNG 或 JPEG 图片");
        };
    }

    private static String mime(String extension) { return extension.equals("png") ? "image/png" : "image/jpeg"; }

    private static void discard(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException failure) {
            LoggerFactory.getLogger(ControlledFiles.class).warn("Unable to remove staged upload");
        }
    }
}

