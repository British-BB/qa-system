package com.campus.qa.common;

import lombok.Getter;

/**
 * A business failure with a readable English message. The handler turns it into the matching
 * HTTP status and JSON envelope, so user-caused problems never surface as a 500.
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static BizException badRequest(String message) {
        return new BizException(400, message);
    }

    public static BizException unauthorized(String message) {
        return new BizException(401, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(403, message);
    }

    public static BizException notFound(String message) {
        return new BizException(404, message);
    }

    public static BizException conflict(String message) {
        return new BizException(409, message);
    }

    public static BizException payloadTooLarge(String message) {
        return new BizException(413, message);
    }
}
