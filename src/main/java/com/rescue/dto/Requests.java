package com.rescue.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public final class Requests {
    private Requests() {}

    public record Register(@NotBlank @Size(max=50) String username, @NotBlank @Size(max=50) String nickname,
                           @NotBlank @Size(max=72) String password) {}
    public record Login(@NotBlank @Size(max=50) String username, @NotBlank @Size(max=72) String password) {}
    public record Profile(@NotBlank @Size(max=50) String nickname, @Size(max=20) String phone,
                          @Email @Size(max=100) String email) {}
    public record PasswordChange(@NotBlank @Size(max=72) String currentPassword,
                                 @NotBlank @Size(max=72) String newPassword) {}
    public record PasswordReset(@NotBlank @Size(max=72) String newPassword) {}
    public record IdentityBind(@NotBlank @Size(max=50) String realName, @NotBlank @Size(max=30) String idNumber) {}
    public record Status(@NotNull @Min(0) @Max(1) Integer status) {}
    public record RoleChange(@NotBlank @Size(max=50) String roleCode) {}
    public record Permissions(@NotNull @Size(max=100) Set<@NotBlank @Size(max=100) String> permissions) {}
    public record DictType(@Size(max=50) String code, @NotBlank @Size(max=100) String name,
                           @Size(max=255) String description, @NotNull @Min(0) @Max(1) Integer status) {}
    public record DictItem(@Size(max=50) String code, @NotBlank @Size(max=100) String label,
                           @NotNull @Min(0) @Max(999999) Integer sortOrder,
                           @NotNull @Min(0) @Max(1) Integer status) {}
    public record Notice(@NotBlank @Size(max=200) String title, @NotBlank @Size(max=10000) String content,
                         @NotBlank @Size(max=50) String noticeType) {}
}

