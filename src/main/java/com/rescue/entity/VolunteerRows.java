package com.rescue.entity;

public final class VolunteerRows {
    private VolunteerRows() {}

    public record ApplicationLock(long id, long userId, int status, String reason) {}
    public record ProfileLock(long id, long userId, int status) {}
}

