package com.campus.qa.vo;

import lombok.Data;

@Data
public class TopQuestionVO {
    private String question;
    private String normalizedQuestion;
    private long questionCount;
    /** A representative qa_log row used to reopen the passages that were shown. */
    private Long logId;
}
