package com.campus.qa.common;

/** Answer generation mode requested by the client/configuration. */
public enum AnswerMode {
    EXTRACTIVE("extractive"), LLM("llm");

    private final String value;

    AnswerMode(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static boolean isLlm(String mode) {
        return LLM.value.equalsIgnoreCase(mode);
    }
}
