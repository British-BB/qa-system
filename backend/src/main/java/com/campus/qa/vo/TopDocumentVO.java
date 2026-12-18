package com.campus.qa.vo;

import lombok.Data;

@Data
public class TopDocumentVO {
    private Long documentId;
    private String title;
    private String courseName;
    private long citationCount;
}
