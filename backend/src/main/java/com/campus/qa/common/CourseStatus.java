package com.campus.qa.common;

public enum CourseStatus {
    ACTIVE, INACTIVE;

    public static boolean isValid(String value) {
        return ACTIVE.name().equals(value) || INACTIVE.name().equals(value);
    }
}
