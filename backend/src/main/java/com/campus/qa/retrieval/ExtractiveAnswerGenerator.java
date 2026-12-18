package com.campus.qa.retrieval;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Default answer generator: no API key required. Joins the top three passages with their
 * citation markers and a readable excerpt, so the answer itself is useful during the demo.
 */
@Component
public class ExtractiveAnswerGenerator implements AnswerGenerator {

    private static final int MAX_PASSAGES = 3;
    private static final int EXCERPT_LENGTH = 240;

    @Override
    public String generate(String question, List<Passage> passages) {
        if (passages == null || passages.isEmpty()) {
            return "";
        }
        StringBuilder answer = new StringBuilder("Based on the most relevant course material passages:\n\n");
        int count = Math.min(MAX_PASSAGES, passages.size());
        for (int i = 0; i < count; i++) {
            Passage passage = passages.get(i);
            answer.append('[').append(i + 1).append("] ").append(passage.getDocumentTitle());
            if (passage.getPageNo() != null) {
                answer.append(", page ").append(passage.getPageNo());
            }
            if (passage.getHeading() != null && !passage.getHeading().isBlank()) {
                answer.append(" — ").append(passage.getHeading());
            }
            answer.append(": ").append(excerpt(passage.getContent())).append('\n');
        }
        answer.append("\nOpen the cited sources below to read the full passages.");
        return answer.toString();
    }

    private String excerpt(String content) {
        if (content == null) {
            return "";
        }
        String clean = content.replaceAll("\\s+", " ").trim();
        if (clean.length() <= EXCERPT_LENGTH) {
            return clean;
        }
        int cut = EXCERPT_LENGTH;
        if (Character.isHighSurrogate(clean.charAt(cut - 1))) {
            cut--;
        }
        // Prefer a space boundary for Latin text; CJK text has none and is cut as is.
        int space = clean.lastIndexOf(' ', cut);
        if (space > EXCERPT_LENGTH * 0.7) {
            cut = space;
        }
        return clean.substring(0, cut).trim() + "…";
    }
}
