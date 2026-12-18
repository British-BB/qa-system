package com.campus.qa.dto;

import lombok.Data;

@Data
public class AskRequest {
    private String question;
    private Long courseId;
}
