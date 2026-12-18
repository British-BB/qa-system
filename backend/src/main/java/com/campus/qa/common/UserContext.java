package com.campus.qa.common;

/** Request-scoped holder for the authenticated user. Always cleared by the auth interceptor. */
public final class UserContext {

    private static final ThreadLocal<LoginUser> CURRENT = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        CURRENT.set(user);
    }

    public static LoginUser get() {
        return CURRENT.get();
    }

    public static LoginUser require() {
        LoginUser user = CURRENT.get();
        if (user == null) {
            throw BizException.unauthorized("Please log in first.");
        }
        return user;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
