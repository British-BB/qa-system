package com.campus.qa.common;

public enum UserStatus {
    ACTIVE, DISABLED;

    public static boolean isValid(String value) {
        return ACTIVE.name().equals(value) || DISABLED.name().equals(value);
    }
}
