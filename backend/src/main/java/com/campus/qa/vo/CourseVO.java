package com.campus.qa.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CourseVO {
    private Long id;
    private String code;
    private String name;
    private String description;
    private Long ownerId;
    private String ownerName;
    private String status;
    private long documentCount;
    private LocalDateTime createdAt;
}
