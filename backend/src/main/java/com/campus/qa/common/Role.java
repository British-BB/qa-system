package com.campus.qa.common;

public enum Role {
    STUDENT, INSTRUCTOR, ADMIN;

    public static Role parse(String value) {
        if (value == null) {
            return null;
        }
        for (Role role : values()) {
            if (role.name().equalsIgnoreCase(value.trim())) {
                return role;
            }
        }
        return null;
    }
}
