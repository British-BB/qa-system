package com.campus.qa.retrieval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns a question into retrieval terms: lowercase Latin words (stopwords and single letters
 * dropped), overlapping bigrams for CJK runs, deduplicated in order and capped at 12 terms.
 * A single CJK character is kept only when the whole question is that one character.
 */
@Component
public class Tokenizer {

    private static final int MAX_TERMS = 12;

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "then", "else", "of", "to", "in", "on", "at",
            "by", "for", "with", "from", "as", "is", "are", "was", "were", "be", "been", "being", "am",
            "do", "does", "did", "done", "have", "has", "had", "having", "i", "you", "he", "she", "it",
            "we", "they", "me", "my", "your", "our", "their", "them", "his", "her", "its", "this",
            "that", "these", "those", "what", "which", "who", "whom", "whose", "when", "where", "why",
            "how", "can", "could", "should", "would", "may", "might", "must", "shall", "will", "not",
            "no", "yes", "so", "than", "too", "very", "just", "about", "into", "over", "under", "after",
            "before", "between", "through", "during", "without", "within", "also", "there", "here",
            "such", "any", "all", "both", "each", "more", "most", "some", "much", "many", "own", "same",
            "only", "other", "again", "once", "up", "down", "out", "off", "please", "tell", "explain",
            "describe", "give", "list", "show", "need", "want", "know");

    public List<String> tokenize(String text) {
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        if (text == null) {
            return new ArrayList<>();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        boolean wholeOneCjk = lower.codePointCount(0, lower.length()) == 1
                && isCjk(lower.codePointAt(0));

        StringBuilder latin = new StringBuilder();
        StringBuilder cjk = new StringBuilder();
        int i = 0;
        while (i < lower.length()) {
            int cp = lower.codePointAt(i);
            int width = Character.charCount(cp);
            if (isCjk(cp)) {
                flushLatin(latin, terms);
                cjk.appendCodePoint(cp);
            } else if (Character.isLetter(cp)) {
                flushCjk(cjk, terms, wholeOneCjk);
                latin.appendCodePoint(cp);
            } else {
                flushLatin(latin, terms);
                flushCjk(cjk, terms, wholeOneCjk);
            }
            i += width;
        }
        flushLatin(latin, terms);
        flushCjk(cjk, terms, wholeOneCjk);

        List<String> result = new ArrayList<>();
        for (String term : terms) {
            if (result.size() >= MAX_TERMS) {
                break;
            }
            result.add(term);
        }
        return result;
    }

    private void flushLatin(StringBuilder latin, LinkedHashSet<String> terms) {
        if (latin.length() == 0) {
            return;
        }
        String token = latin.toString();
        latin.setLength(0);
        if (token.length() > 1 && !STOP_WORDS.contains(token)) {
            terms.add(token);
        }
    }

    private void flushCjk(StringBuilder cjk, LinkedHashSet<String> terms, boolean wholeOneCjk) {
        if (cjk.length() == 0) {
            return;
        }
        String token = cjk.toString();
        cjk.setLength(0);
        int[] codePoints = token.codePoints().toArray();
        if (codePoints.length == 1) {
            if (wholeOneCjk) {
                terms.add(token);
            }
            return;
        }
        for (int i = 0; i + 1 < codePoints.length; i++) {
            terms.add(new String(codePoints, i, 2));
        }
    }

    private boolean isCjk(int cp) {
        Character.UnicodeScript script = Character.UnicodeScript.of(cp);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || script == Character.UnicodeScript.HANGUL;
    }
}
