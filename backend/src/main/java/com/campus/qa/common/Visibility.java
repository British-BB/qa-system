package com.campus.qa.common;

public enum Visibility {
    PUBLIC, PRIVATE;

    public static Visibility parse(String value) {
        if (value == null) {
            return null;
        }
        for (Visibility v : values()) {
            if (v.name().equalsIgnoreCase(value.trim())) {
                return v;
            }
        }
        return null;
    }
}
