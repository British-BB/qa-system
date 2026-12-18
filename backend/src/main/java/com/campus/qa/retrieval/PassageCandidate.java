package com.campus.qa.retrieval;

import lombok.Data;

/** Result row of a retrieval query; MyBatis maps snake_case columns to these fields. */
@Data
public class PassageCandidate {
    private Long chunkId;
    private Long documentId;
    private Integer chunkIndex;
    private Integer pageNo;
    private String heading;
    private String content;
    private String documentTitle;
    private Long courseId;
    private String courseName;
    /** MySQL MATCH relevance; 0 for rows found by the LIKE fallback. */
    private Double relevance;
}
