package com.rescue.vo;

import com.rescue.entity.Rows;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public final class Views {
    private Views() {}

    public record Account(long id, String username, String nickname, String phone, String email,
                          int status, LocalDateTime createdAt, List<Rows.Role> roles, boolean identityBound) {}
    public record Identity(boolean bound, String maskedName, String maskedIdNumber, LocalDateTime boundAt, String notice) {}
    public record Session(boolean authenticated, Long id, String username, Set<String> roles, Set<String> permissions) {
        public static Session guest() { return new Session(false, null, null, Set.of(), Set.of()); }
    }
    public record RoleDetail(Rows.Role role, List<String> permissions, Set<String> editableScope) {}
    public record PublicNotice(long id, String title, String content, String noticeType, LocalDateTime publishedAt) {
        public static PublicNotice of(Rows.Notice n) {
            return new PublicNotice(n.id(), n.title(), n.content(), n.noticeType(), n.publishedAt());
        }
    }
}

