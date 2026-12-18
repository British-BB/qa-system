package com.campus.qa.vo;

import lombok.Data;

@Data
public class FaqMatchVO {
    private Long id;
    private Long courseId;
    private String courseName;
    private String question;
    private String answer;
    /** EXACT or KEYWORD */
    private String matchType;
}
