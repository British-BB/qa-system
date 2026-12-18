package com.campus.qa.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class QaHistoryDetailVO {
    private Long id;
    private String question;
    private String answerSource;
    private String answer;
    private String mode;
    private Long courseId;
    private String courseName;
    private Integer passageCount;
    private Integer latencyMs;
    private Double retrievalScore;
    private String feedback;
    private LocalDateTime createdAt;
    private List<PassageVO> passages = new ArrayList<>();
}
