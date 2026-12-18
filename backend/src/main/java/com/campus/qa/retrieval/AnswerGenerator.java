package com.campus.qa.retrieval;

import java.util.List;

/**
 * Answer generation seam. Extractive is always available; the LLM implementation is selected
 * by configuration. A change of generator must never change retrieval or citations.
 */
public interface AnswerGenerator {

    /** Returns a plain-text answer built from the given passages (already ordered by score). */
    String generate(String question, List<Passage> passages);
}
