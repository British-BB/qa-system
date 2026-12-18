package com.campus.qa.dto;

import lombok.Data;

@Data
public class CourseRequest {
    private String code;
    private String name;
    private String description;
    private Long ownerId;
    private String status;
}
