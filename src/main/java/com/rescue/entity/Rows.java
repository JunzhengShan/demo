package com.rescue.entity;

import java.time.LocalDateTime;

public final class Rows {
    private Rows() {}

    public record User(long id, String username, String passwordHash, String nickname, String phone,
                       String email, int status, long sessionVersion, LocalDateTime createdAt) {}
    public record LoginState(long id, String username, int status, long sessionVersion) {}
    public record Role(long id, String roleCode, String roleName, int status) {}
    public record Permission(long id, String permissionCode, String permissionName, String moduleCode, int status) {}
    public record Authority(String roleCode, String permissionCode) {}
    public record Identity(long userId, String realName, byte[] idCardEncrypted, int cipherKeyVersion,
                           LocalDateTime boundAt) {}
    public record DictType(long id, String dictCode, String dictName, String description, int status) {}
    public record DictItem(long id, long dictTypeId, String itemCode, String itemLabel, int sortOrder, int status) {}
    public record Notice(long id, String title, String content, String noticeType, int status,
                         LocalDateTime publishedAt, LocalDateTime updatedAt) {}
    public record Audit(long id, Long operatorId, String operatorName, String moduleCode, String operationType,
                        String businessType, Long businessId, int result, LocalDateTime operatedAt) {}
}

