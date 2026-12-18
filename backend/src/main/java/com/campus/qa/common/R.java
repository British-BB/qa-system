package com.campus.qa.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Uniform API envelope: {code, msg, data}. code is the HTTP status on success (200) and the
 * matching HTTP error status on failure; data is never returned as null by list endpoints.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class R<T> {

    private int code;
    private String msg;
    private T data;

    public static <T> R<T> ok(T data) {
        return new R<>(200, "success", data);
    }

    public static R<Void> ok() {
        return new R<>(200, "success", null);
    }

    public static <T> R<T> okMessage(String msg, T data) {
        return new R<>(200, msg, data);
    }

    public static <T> R<T> fail(int code, String msg) {
        return new R<>(code, msg, null);
    }
}
