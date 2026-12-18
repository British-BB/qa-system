package com.campus.qa.vo;

import lombok.Data;

@Data
public class ChunkDetailVO {
    private Long id;
    private Long documentId;
    private String documentTitle;
    private String courseName;
    private String fileType;
    private Integer chunkIndex;
    private Integer pageNo;
    private String heading;
    private String content;
    private Integer charCount;
}
