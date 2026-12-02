package com.rescue.common;

import java.util.List;

public record Page<T>(List<T> items, long total, int page, int size) {
    public record Request(int page, int size) {
        public Request {
            if (page < 1 || page > 100000 || size < 1 || size > 100) {
                throw Problem.invalid("分页参数无效");
            }
        }

        public int offset() { return (page - 1) * size; }
    }
}

