package com.rescue.common;

import org.springframework.http.HttpStatus;

public final class Problem extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public Problem(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }

    public static Problem invalid(String message) {
        return new Problem(HttpStatus.BAD_REQUEST, "INVALID", message);
    }

    public static Problem forbidden(String message) {
        return new Problem(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static Problem missing(String message) {
        return new Problem(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static Problem conflict(String message) {
        return new Problem(HttpStatus.CONFLICT, "CONFLICT", message);
    }
}

