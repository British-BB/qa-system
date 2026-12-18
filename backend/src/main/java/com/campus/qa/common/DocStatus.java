package com.campus.qa.common;

public enum DocStatus {
    UPLOADED, PARSING, INDEXED, FAILED;

    public static boolean isValid(String value) {
        for (DocStatus status : values()) {
            if (status.name().equals(value)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isParsing(String value) {
        return PARSING.name().equals(value);
    }
}
