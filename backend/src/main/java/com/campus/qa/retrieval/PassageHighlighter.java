package com.campus.qa.retrieval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the highlighted snippet at query time. The text is escaped BEFORE any markup is
 * added; overlapping matches are merged; the window is at most 240 characters around the
 * first hit with a 40-character lead-in; surrogate pairs are never split.
 */
@Component
public class PassageHighlighter {

    private static final int SNIPPET_LENGTH = 240;
    private static final int LEAD_IN = 40;
    private static final String ELLIPSIS = "\u2026";

    public String highlight(String content, List<String> terms) {
        if (content == null) {
            return "";
        }
        List<String> cleanTerms = terms == null ? List.of() : terms.stream()
                .filter(term -> term != null && !term.isBlank())
                .distinct()
                .toList();

        int firstHit = firstHit(content, cleanTerms);
        int start = 0;
        int end = content.length();
        if (content.length() > SNIPPET_LENGTH) {
            if (firstHit >= 0) {
                start = Math.max(0, firstHit - LEAD_IN);
                end = Math.min(content.length(), start + SNIPPET_LENGTH);
                start = Math.max(0, end - SNIPPET_LENGTH);
            } else {
                end = SNIPPET_LENGTH;
            }
            if (start > 0 && Character.isLowSurrogate(content.charAt(start))) {
                start--;
            }
            if (end < content.length() && Character.isLowSurrogate(content.charAt(end))) {
                end--;
            }
        }

        String window = content.substring(start, end);
        List<int[]> intervals = mergeIntervals(window, cleanTerms);
        StringBuilder out = new StringBuilder();
        if (start > 0) {
            out.append(ELLIPSIS);
        }
        int cursor = 0;
        for (int[] interval : intervals) {
            if (interval[0] > cursor) {
                out.append(escapeHtml(window.substring(cursor, interval[0])));
            }
            out.append("<em>").append(escapeHtml(window.substring(interval[0], interval[1]))).append("</em>");
            cursor = interval[1];
        }
        if (cursor < window.length()) {
            out.append(escapeHtml(window.substring(cursor)));
        }
        if (end < content.length()) {
            out.append(ELLIPSIS);
        }
        return out.toString();
    }

    private int firstHit(String content, List<String> terms) {
        if (terms.isEmpty()) {
            return -1;
        }
        Matcher matcher = anyTermPattern(terms).matcher(content);
        return matcher.find() ? matcher.start() : -1;
    }

    private List<int[]> mergeIntervals(String window, List<String> terms) {
        List<int[]> all = new ArrayList<>();
        for (String term : terms) {
            Pattern pattern = Pattern.compile(Pattern.quote(term),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            Matcher matcher = pattern.matcher(window);
            int from = 0;
            while (from <= window.length() && matcher.find(from)) {
                all.add(new int[]{matcher.start(), matcher.end()});
                from = matcher.start() + 1;
            }
        }
        if (all.isEmpty()) {
            return all;
        }
        all.sort(Comparator.<int[]>comparingInt(i -> i[0]).thenComparingInt(i -> i[1]));
        List<int[]> merged = new ArrayList<>();
        int[] current = new int[]{all.get(0)[0], all.get(0)[1]};
        for (int i = 1; i < all.size(); i++) {
            int[] next = all.get(i);
            if (next[0] <= current[1]) {
                current[1] = Math.max(current[1], next[1]);
            } else {
                merged.add(current);
                current = new int[]{next[0], next[1]};
            }
        }
        merged.add(current);
        return merged;
    }

    private Pattern anyTermPattern(List<String> terms) {
        StringBuilder regex = new StringBuilder();
        terms.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .forEach(term -> {
                    if (regex.length() > 0) {
                        regex.append('|');
                    }
                    regex.append(Pattern.quote(term));
                });
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private String escapeHtml(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }
}
