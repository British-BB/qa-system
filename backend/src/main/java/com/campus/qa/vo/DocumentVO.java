package com.campus.qa.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DocumentVO {
    private Long id;
    private Long courseId;
    private String courseName;
    private Long uploaderId;
    private String uploaderName;
    private String title;
    private String originalName;
    private String fileType;
    private Long sizeBytes;
    private Integer pageCount;
    private String status;
    private String parseError;
    private Integer chunkCount;
    private String checksum;
    private String visibility;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
