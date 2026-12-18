package com.campus.qa.vo;

import lombok.Data;

@Data
public class PassageVO {
    private Long chunkId;
    private Long documentId;
    private String documentTitle;
    private Long courseId;
    private String courseName;
    private Integer pageNo;
    private String heading;
    private String snippet;
    private double score;
}
