package com.campus.qa.retrieval;

import lombok.Data;

/** A cited chunk joined with its document, used to rebuild a past answer's sources. */
@Data
public class CitationRow {
    private Long chunkId;
    private Long documentId;
    private String documentTitle;
    private Long courseId;
    private String courseName;
    private Integer pageNo;
    private String heading;
    private String content;
    private Integer rankNo;
    private Double score;
}
