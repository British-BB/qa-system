package com.campus.qa.retrieval;

import com.campus.qa.common.DocStatus;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.Visibility;
import com.campus.qa.config.QaProperties;
import com.campus.qa.mapper.DocChunkMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Retrieval flow: (1) ngram full-text candidates, (2) LIKE fallback only on zero candidates,
 * (3) Java rerank with the fixed formula, (4) drop low scores and keep the top K.
 */
@Service
@RequiredArgsConstructor
public class RetrievalServiceImpl implements RetrievalService {

    private final DocChunkMapper chunkMapper;
    private final RetrievalScorer scorer;
    private final PassageHighlighter highlighter;
    private final QaProperties properties;

    @Override
    public List<Passage> search(List<String> terms, Long courseId, LoginUser viewer) {
        List<Passage> results = new ArrayList<>();
        if (terms == null || terms.isEmpty()) {
            return results;
        }
        QaProperties.Retrieval cfg = properties.getRetrieval();
        int viewAllPrivate = viewer.isAdmin() ? 1 : 0;

        String booleanQuery = String.join(" ", terms);
        List<PassageCandidate> candidates = chunkMapper.searchFulltext(
                booleanQuery, courseId, viewer.id(), viewAllPrivate,
                DocStatus.INDEXED.name(), Visibility.PUBLIC.name(), cfg.getCandidateLimit());

        if (candidates.isEmpty()) {
            // Deliberate tradeoff: correctness first. This only runs when full-text found nothing.
            List<String> likeTerms = terms.stream()
                    .sorted(Comparator.comparingInt(String::length).reversed())
                    .limit(3)
                    .toList();
            candidates = chunkMapper.searchLike(
                    likeTerms, courseId, viewer.id(), viewAllPrivate,
                    DocStatus.INDEXED.name(), Visibility.PUBLIC.name(), cfg.getLikeLimit());
        }
        if (candidates.isEmpty()) {
            return results;
        }

        double maxRelevance = candidates.stream()
                .mapToDouble(c -> c.getRelevance() == null ? 0.0 : c.getRelevance())
                .max()
                .orElse(0.0);

        for (PassageCandidate candidate : candidates) {
            double score = scorer.score(candidate, terms, maxRelevance, cfg.getProximityWindow());
            if (score < cfg.getMinScore()) {
                continue;
            }
            Passage passage = new Passage();
            passage.setChunkId(candidate.getChunkId());
            passage.setDocumentId(candidate.getDocumentId());
            passage.setDocumentTitle(candidate.getDocumentTitle());
            passage.setCourseId(candidate.getCourseId());
            passage.setCourseName(candidate.getCourseName());
            passage.setPageNo(candidate.getPageNo());
            passage.setHeading(candidate.getHeading());
            passage.setContent(candidate.getContent());
            passage.setSnippet(highlighter.highlight(candidate.getContent(), terms));
            passage.setScore(round4(score));
            results.add(passage);
        }

        results.sort(Comparator.comparingDouble(Passage::getScore).reversed()
                .thenComparing(Passage::getDocumentId)
                .thenComparing(Passage::getChunkId));
        if (results.size() > cfg.getTopK()) {
            return new ArrayList<>(results.subList(0, cfg.getTopK()));
        }
        return results;
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
