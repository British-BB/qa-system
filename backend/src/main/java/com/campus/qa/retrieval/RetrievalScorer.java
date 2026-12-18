package com.campus.qa.retrieval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Reranks MySQL candidates with the fixed formula
 * score = 0.55 * matchNorm + 0.30 * coverage + 0.15 * proximity
 * where matchNorm normalises the MySQL relevance to the best candidate, coverage is the
 * weighted fraction of matched terms (a term found in the heading counts double, in both the
 * numerator and the denominator) and proximity is 1 when every matched term fits into one
 * 200-character window.
 */
@Component
public class RetrievalScorer {

    public double score(PassageCandidate candidate, List<String> terms, double maxRelevance,
                        int proximityWindow) {
        String content = candidate.getContent() == null ? "" : candidate.getContent().toLowerCase(Locale.ROOT);
        String heading = candidate.getHeading() == null ? "" : candidate.getHeading().toLowerCase(Locale.ROOT);

        double matchedWeight = 0.0;
        double totalWeight = 0.0;
        List<String> matchedTerms = new ArrayList<>();
        for (String term : terms) {
            boolean inContent = content.contains(term);
            boolean inHeading = heading.contains(term);
            boolean matched = inContent || inHeading;
            double weight = inHeading ? 2.0 : 1.0;
            totalWeight += weight;
            if (matched) {
                matchedWeight += weight;
                matchedTerms.add(term);
            }
        }
        double coverage = totalWeight == 0 ? 0.0 : matchedWeight / totalWeight;

        double relevance = candidate.getRelevance() == null ? 0.0 : candidate.getRelevance();
        double matchNorm = maxRelevance > 0 ? Math.min(1.0, relevance / maxRelevance) : 0.0;

        double proximity = proximity(matchedTerms, content + "\n" + heading, proximityWindow);
        return 0.55 * matchNorm + 0.30 * coverage + 0.15 * proximity;
    }

    /** 1.0 when at least one occurrence of every matched term fits in one window, else 0.0. */
    private double proximity(List<String> matchedTerms, String text, int window) {
        if (matchedTerms.isEmpty()) {
            return 0.0;
        }
        if (matchedTerms.size() == 1) {
            return 1.0;
        }
        List<Occurrence> occurrences = new ArrayList<>();
        for (int t = 0; t < matchedTerms.size(); t++) {
            String term = matchedTerms.get(t);
            int from = 0;
            int found = 0;
            while (found < 200) {
                int index = text.indexOf(term, from);
                if (index < 0) {
                    break;
                }
                occurrences.add(new Occurrence(index, index + term.length(), t));
                from = index + 1;
                found++;
            }
        }
        occurrences.sort(Comparator.comparingInt(Occurrence::start));
        int[] counts = new int[matchedTerms.size()];
        int covered = 0;
        int left = 0;
        for (int right = 0; right < occurrences.size(); right++) {
            Occurrence current = occurrences.get(right);
            if (counts[current.term()]++ == 0) {
                covered++;
            }
            while (covered == matchedTerms.size()) {
                Occurrence first = occurrences.get(left);
                if (current.end() - first.start() <= window) {
                    return 1.0;
                }
                if (--counts[first.term()] == 0) {
                    covered--;
                }
                left++;
            }
        }
        return 0.0;
    }

    private record Occurrence(int start, int end, int term) {
    }
}
