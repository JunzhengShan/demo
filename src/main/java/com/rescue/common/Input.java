package com.rescue.common;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class Input {
    private Input() {}

    public static String text(String value, int max, String label) {
        if (value == null || value.strip().isEmpty() || value.strip().length() > max) {
            throw Problem.invalid(label + "长度不符合要求");
        }
        return value.strip();
    }

    public static String optional(String value, int max, String label) {
        return value == null || value.isBlank() ? null : text(value, max, label);
    }

    public static String username(String value) {
        String normalized = text(value, 50, "用户名").toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z0-9_][a-z0-9_.-]{2,49}")) {
            throw Problem.invalid("用户名须为 3 至 50 位字母、数字或允许的连接符");
        }
        return normalized;
    }

    public static String code(String value) {
        String code = text(value, 50, "编码").toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_][A-Z0-9_-]{0,49}")) throw Problem.invalid("编码格式无效");
        return code;
    }

    public static String password(String value) {
        if (value == null || value.isBlank() || value.length() < 10
                || value.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw Problem.invalid("密码至少 10 个字符，且 UTF-8 编码不超过 72 字节");
        }
        return value;
    }

    public static int status(int value) {
        if (value < 0 || value > 1) throw Problem.invalid("状态只能是启用或停用");
        return value;
    }

    public static String search(String value) {
        return optional(value, 100, "搜索词");
    }
}

