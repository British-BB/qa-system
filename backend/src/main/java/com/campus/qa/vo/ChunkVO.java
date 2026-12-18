package com.campus.qa.vo;

import lombok.Data;

@Data
public class ChunkVO {
    private Long id;
    private Long documentId;
    private Integer chunkIndex;
    private Integer pageNo;
    private String heading;
    private String content;
    private Integer charCount;
}
