package com.campus.qa.dto;

import lombok.Data;

@Data
public class FaqRequest {
    private Long courseId;
    private String question;
    private String answer;
    private String keywords;
    private String status;
}
