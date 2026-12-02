package com.rescue.common;

public record Api<T>(String code, String message, T data) {
    public static <T> Api<T> ok(T data) {
        return new Api<>("OK", "成功", data);
    }

    public static Api<Void> error(String code, String message) {
        return new Api<>(code, message, null);
    }
}

