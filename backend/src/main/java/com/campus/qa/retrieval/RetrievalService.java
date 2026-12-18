package com.campus.qa.retrieval;

import com.campus.qa.common.LoginUser;

import java.util.List;

/** Retrieval seam: the Q&A service only depends on this contract, not on the SQL details. */
public interface RetrievalService {

    /**
     * Returns at most the configured top-K passages with score >= the configured minimum,
     * ordered by score. An empty list means no passage survived.
     */
    List<Passage> search(List<String> terms, Long courseId, LoginUser viewer);
}
