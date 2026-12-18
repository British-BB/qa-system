package com.campus.qa.retrieval;

import lombok.Data;

/** A scored passage after Java reranking; snippet contains the escaped, <em>-highlighted text. */
@Data
public class Passage {
    private Long chunkId;
    private Long documentId;
    private String documentTitle;
    private Long courseId;
    private String courseName;
    private Integer pageNo;
    private String heading;
    private String content;
    private String snippet;
    private double score;
}
