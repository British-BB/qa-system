package com.campus.qa.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FaqVO {
    private Long id;
    private Long courseId;
    private String courseName;
    private String question;
    private String answer;
    private String keywords;
    private Integer hitCount;
    private String status;
    private Long createdBy;
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
