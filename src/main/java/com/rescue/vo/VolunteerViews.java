package com.rescue.vo;

import java.time.LocalDateTime;

public final class VolunteerViews {
    private VolunteerViews() {}

    public record Application(long id, String applicationNo, long userId, String username, String nickname,
                              String reason, String experience, int status, String reviewerName,
                              String reviewComment, LocalDateTime reviewedAt, LocalDateTime createdAt) {}

    public record Profile(long id, String volunteerNo, long userId, String username, String nickname,
                          long applicationId, LocalDateTime joinedAt, int status, LocalDateTime revokedAt,
                          String revokeReason, LocalDateTime updatedAt) {}

    public record Revocation(long id, long applicationId, String applicationNo, String operatorName,
                             String reason, LocalDateTime revokedAt) {}

    public record Qualification(String state, boolean identityBound, boolean canApply,
                                Integer latestApplicationStatus, Profile profile) {}
}

