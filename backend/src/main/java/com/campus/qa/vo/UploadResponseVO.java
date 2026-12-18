package com.campus.qa.vo;

import lombok.Data;

@Data
public class UploadResponseVO {
    private Long documentId;
    private boolean duplicated;
    private String status;
    private String title;
    private String message;
}
