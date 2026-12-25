package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.common.AnswerMode;
import com.campus.qa.common.AnswerSource;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.CourseStatus;
import com.campus.qa.common.FaqStatus;
import com.campus.qa.common.Feedback;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.PageResult;
import com.campus.qa.config.QaProperties;
import com.campus.qa.dto.AskRequest;
import com.campus.qa.entity.Course;
import com.campus.qa.entity.Faq;
import com.campus.qa.entity.QaCitation;
import com.campus.qa.entity.QaLog;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.mapper.FaqMapper;
import com.campus.qa.mapper.QaCitationMapper;
import com.campus.qa.mapper.QaLogMapper;
import com.campus.qa.retrieval.CitationRow;
import com.campus.qa.retrieval.ExtractiveAnswerGenerator;
import com.campus.qa.retrieval.LlmAnswerGenerator;
import com.campus.qa.retrieval.Passage;
import com.campus.qa.retrieval.PassageHighlighter;
import com.campus.qa.retrieval.RetrievalService;
import com.campus.qa.retrieval.Tokenizer;
import com.campus.qa.vo.AskResponseVO;
import com.campus.qa.vo.FaqMatchVO;
import com.campus.qa.vo.PassageVO;
import com.campus.qa.vo.QaHistoryDetailVO;
import com.campus.qa.vo.QaHistoryItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class QaService {

    private static final String NO_RESULT_MESSAGE =
            "No matching passage was found in the course materials. Try different keywords.";
    private static final double FAQ_KEYWORD_COVERAGE = 0.6;

    private final QaLogMapper qaLogMapper;
    private final QaCitationMapper qaCitationMapper;
    private final FaqMapper faqMapper;
    private final CourseMapper courseMapper;
    private final Tokenizer tokenizer;
    private final RetrievalService retrievalService;
    private final ExtractiveAnswerGenerator extractiveAnswerGenerator;
    private final LlmAnswerGenerator llmAnswerGenerator;
    private final PassageHighlighter highlighter;
    private final AuditService auditService;
    private final QaProperties properties;
    private final TransactionTemplate transactionTemplate;

    public AskResponseVO ask(AskRequest request, LoginUser actor) {
        long startNanos = System.nanoTime();
        if (request == null || request.getQuestion() == null) {
            throw BizException.badRequest("Question is required.");
        }
        String question = request.getQuestion().trim();
        if (question.length() < 2 || question.length() > 200) {
            throw BizException.badRequest("Question must be between 2 and 200 characters.");
        }
        String normalized = normalizeQuestion(question);
        if (normalized.length() < 2) {
            throw BizException.badRequest("Question must contain at least 2 letters or digits.");
        }

        Long courseId = request.getCourseId();
        if (courseId != null) {
            Course course = courseMapper.selectById(courseId);
            if (course == null) {
                throw BizException.badRequest("The selected course does not exist.");
            }
            if (!CourseStatus.ACTIVE.name().equals(course.getStatus())) {
                throw BizException.badRequest("The selected course is not active.");
            }
        }

        String mode = resolveMode();
        List<String> terms = tokenizer.tokenize(normalized);

        // CR-5B (mid-term change): the optional course scope is applied to the FAQ lookup
        // and to the retrieval call below; when absent the visible repository is searched.
        FaqMatch faqMatch = matchFaq(normalized, terms, courseId);
        if (faqMatch != null) {
            Faq faq = faqMatch.faq();
            QaLog logRow = newLog(actor, courseId, question, normalized, mode);
            logRow.setAnswerSource(AnswerSource.FAQ.name());
            logRow.setAnswerText(faq.getAnswer());
            logRow.setFaqId(faq.getId());
            logRow.setPassageCount(0);
            int latency = elapsedMillis(startNanos);
            logRow.setLatencyMs(latency);
            persist(logRow, List.of(), faq.getId());

            AskResponseVO response = new AskResponseVO();
            response.setLogId(logRow.getId());
            response.setAnswerSource(AnswerSource.FAQ.name());
            response.setAnswer(faq.getAnswer());
            response.setFaq(toFaqMatchVo(faqMatch));
            response.setLatencyMs(latency);
            return response;
        }

        List<Passage> passages = retrievalService.search(terms, courseId, actor);
        String answerSource;
        String answer;
        if (passages.isEmpty()) {
            answerSource = AnswerSource.NONE.name();
            answer = NO_RESULT_MESSAGE;
        } else if (AnswerMode.isLlm(mode)) {
            try {
                answer = llmAnswerGenerator.generate(question, passages);
                answerSource = AnswerSource.LLM.name();
            } catch (Exception e) {
                // An LLM failure is never a 500: the user still gets the extractive answer.
                log.warn("LLM answer generation failed, falling back to extractive: {}", e.getMessage());
                answer = extractiveAnswerGenerator.generate(question, passages);
                answerSource = AnswerSource.LLM_FALLBACK.name();
            }
        } else {
            answer = extractiveAnswerGenerator.generate(question, passages);
            answerSource = AnswerSource.EXTRACTIVE.name();
        }

        QaLog logRow = newLog(actor, courseId, question, normalized, mode);
        logRow.setAnswerSource(answerSource);
        logRow.setAnswerText(answer);
        logRow.setPassageCount(passages.size());
        if (!passages.isEmpty()) {
            logRow.setRetrievalScore(BigDecimal.valueOf(passages.get(0).getScore()));
        }
        int latency = elapsedMillis(startNanos);
        logRow.setLatencyMs(latency);
        persist(logRow, passages, null);

        AskResponseVO response = new AskResponseVO();
        response.setLogId(logRow.getId());
        response.setAnswerSource(answerSource);
        response.setAnswer(answer);
        response.setFaq(null);
        response.setLatencyMs(latency);
        response.setPassages(toPassageVos(passages));
        return response;
    }

    /** Inserts the log row and its citation rows in one transaction. */
    private void persist(QaLog logRow, List<Passage> passages, Long faqIdToIncrement) {
        transactionTemplate.executeWithoutResult(status -> {
            if (faqIdToIncrement != null) {
                faqMapper.update(null, new LambdaUpdateWrapper<Faq>()
                        .eq(Faq::getId, faqIdToIncrement)
                        .setSql("hit_count = hit_count + 1"));
            }
            qaLogMapper.insert(logRow);
            for (int i = 0; i < passages.size(); i++) {
                QaCitation citation = new QaCitation();
                citation.setQaLogId(logRow.getId());
                citation.setChunkId(passages.get(i).getChunkId());
                citation.setRankNo(i + 1);
                citation.setScore(BigDecimal.valueOf(passages.get(i).getScore()));
                qaCitationMapper.insert(citation);
            }
        });
    }

    public PageResult<QaHistoryItemVO> history(int page, int size, LoginUser actor) {
        IPage<QaHistoryItemVO> result = qaLogMapper.selectHistoryPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), actor.id());
        return PageResult.of(result);
    }

    /**
     * CR-5A: instructors review questions students marked "Not helpful" and convert them
     * into FAQs. Instructors only see logs for courses they own; admins see all courses.
     */
    public PageResult<QaHistoryItemVO> lowSatisfaction(int page, int size, Long courseId, LoginUser actor) {
        if (!actor.isInstructor() && !actor.isAdmin()) {
            throw BizException.forbidden("Only instructors and administrators can view low-satisfaction questions.");
        }
        Long ownerScope = actor.isAdmin() ? null : actor.id();
        if (courseId != null) {
            Course course = courseMapper.selectById(courseId);
            if (course == null) {
                throw BizException.notFound("Course not found.");
            }
            if (ownerScope != null && !course.getOwnerId().equals(ownerScope)) {
                throw BizException.forbidden("You can only view low-satisfaction questions for your own courses.");
            }
        }
        IPage<QaHistoryItemVO> result = qaLogMapper.selectLowSatisfactionPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)),
                ownerScope, courseId, Feedback.DOWN.name());
        return PageResult.of(result);
    }

    public QaHistoryDetailVO detail(Long logId, LoginUser actor) {
        QaLog logRow = requireLog(logId);
        if (!logRow.getUserId().equals(actor.id()) && !actor.isAdmin()) {
            throw BizException.forbidden("You can only view your own query history.");
        }
        return buildDetail(logRow);
    }

    /** Instructor statistics can reopen a top question only when the log belongs to their course. */
    public QaHistoryDetailVO detailForStats(Long logId, LoginUser actor) {
        QaLog logRow = requireLog(logId);
        if (actor.isInstructor()) {
            Course course = logRow.getCourseId() == null ? null : courseMapper.selectById(logRow.getCourseId());
            if (course == null || !course.getOwnerId().equals(actor.id())) {
                throw BizException.forbidden("You can only view query details for your own courses.");
            }
        }
        return buildDetail(logRow);
    }

    @Transactional
    public void feedback(Long logId, Boolean helpful, LoginUser actor) {
        if (helpful == null) {
            throw BizException.badRequest("Feedback must be 'helpful: true' or 'helpful: false'.");
        }
        QaLog logRow = requireLog(logId);
        if (!logRow.getUserId().equals(actor.id())) {
            throw BizException.forbidden("You can only give feedback on your own questions.");
        }
        String target = helpful ? Feedback.UP.name() : Feedback.DOWN.name();
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("id", logId);
        before.put("feedback", logRow.getFeedback());
        qaLogMapper.update(null, new LambdaUpdateWrapper<QaLog>()
                .eq(QaLog::getId, logId)
                .set(QaLog::getFeedback, target));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", logId);
        after.put("feedback", target);
        auditService.log(actor.id(), AuditModule.QA, AuditAction.FEEDBACK, logId, before, after);
    }

    // ------------------------------------------------------------------ internals

    private QaLog newLog(LoginUser actor, Long courseId, String question, String normalized, String mode) {
        QaLog logRow = new QaLog();
        logRow.setUserId(actor.id());
        logRow.setCourseId(courseId);
        logRow.setQuestion(question);
        logRow.setNormalizedQuestion(normalized);
        logRow.setMode(mode);
        return logRow;
    }

    private String resolveMode() {
        if (AnswerMode.isLlm(properties.getAnswer().getMode()) && properties.getLlm().isEnabled()) {
            return AnswerMode.LLM.getValue();
        }
        return AnswerMode.EXTRACTIVE.getValue();
    }

    private String normalizeQuestion(String raw) {
        String normalized = raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        normalized = normalized.replaceAll("[\\p{Punct}。！？；，、：…]+$", "");
        return normalized.trim();
    }

    private FaqMatch matchFaq(String normalized, List<String> queryTerms, Long courseId) {
        List<Faq> faqs = faqMapper.selectList(new LambdaQueryWrapper<Faq>()
                .eq(Faq::getStatus, FaqStatus.ACTIVE.name())
                .eq(courseId != null, Faq::getCourseId, courseId)
                .orderByAsc(Faq::getId));
        if (faqs.isEmpty()) {
            return null;
        }
        for (Faq faq : faqs) {
            if (normalized.equals(normalizeQuestion(faq.getQuestion()))) {
                return new FaqMatch(faq, "EXACT");
            }
        }
        if (queryTerms.size() < 3) {
            return null;
        }
        FaqMatch best = null;
        double bestCoverage = 0.0;
        for (Faq faq : faqs) {
            List<String> keywords = splitKeywords(faq.getKeywords());
            if (keywords.isEmpty()) {
                continue;
            }
            int covered = 0;
            for (String keyword : keywords) {
                if (keywordCovered(keyword, normalized, queryTerms)) {
                    covered++;
                }
            }
            double coverage = (double) covered / keywords.size();
            if (coverage >= FAQ_KEYWORD_COVERAGE && coverage > bestCoverage) {
                bestCoverage = coverage;
                best = new FaqMatch(faq, "KEYWORD");
            }
        }
        return best;
    }

    private List<String> splitKeywords(String keywords) {
        if (keywords == null || keywords.isBlank()) {
            return List.of();
        }
        return Arrays.stream(keywords.split("[,，、;；]"))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
    }

    private boolean keywordCovered(String keyword, String normalizedQuestion, List<String> queryTerms) {
        String normalizedKeyword = normalizeQuestion(keyword);
        if (normalizedKeyword.isEmpty()) {
            return false;
        }
        if (normalizedQuestion.contains(normalizedKeyword)) {
            return true;
        }
        List<String> keywordTerms = tokenizer.tokenize(normalizedKeyword);
        return !keywordTerms.isEmpty() && queryTerms.containsAll(keywordTerms);
    }

    private FaqMatchVO toFaqMatchVo(FaqMatch match) {
        Faq faq = match.faq();
        FaqMatchVO vo = new FaqMatchVO();
        vo.setId(faq.getId());
        vo.setCourseId(faq.getCourseId());
        Course course = faq.getCourseId() == null ? null : courseMapper.selectById(faq.getCourseId());
        if (course != null) {
            vo.setCourseName(course.getName());
        }
        vo.setQuestion(faq.getQuestion());
        vo.setAnswer(faq.getAnswer());
        vo.setMatchType(match.matchType());
        return vo;
    }

    private List<PassageVO> toPassageVos(List<Passage> passages) {
        List<PassageVO> list = new ArrayList<>();
        for (Passage passage : passages) {
            PassageVO vo = new PassageVO();
            vo.setChunkId(passage.getChunkId());
            vo.setDocumentId(passage.getDocumentId());
            vo.setDocumentTitle(passage.getDocumentTitle());
            vo.setCourseId(passage.getCourseId());
            vo.setCourseName(passage.getCourseName());
            vo.setPageNo(passage.getPageNo());
            vo.setHeading(passage.getHeading());
            vo.setSnippet(passage.getSnippet());
            vo.setScore(passage.getScore());
            list.add(vo);
        }
        return list;
    }

    private QaHistoryDetailVO buildDetail(QaLog logRow) {
        QaHistoryDetailVO vo = new QaHistoryDetailVO();
        vo.setId(logRow.getId());
        vo.setQuestion(logRow.getQuestion());
        vo.setAnswer(logRow.getAnswerText());
        vo.setAnswerSource(logRow.getAnswerSource());
        vo.setMode(logRow.getMode());
        vo.setCourseId(logRow.getCourseId());
        vo.setPassageCount(logRow.getPassageCount());
        vo.setLatencyMs(logRow.getLatencyMs());
        vo.setRetrievalScore(logRow.getRetrievalScore() == null
                ? null : logRow.getRetrievalScore().doubleValue());
        vo.setFeedback(logRow.getFeedback());
        vo.setCreatedAt(logRow.getCreatedAt());
        if (logRow.getCourseId() != null) {
            Course course = courseMapper.selectById(logRow.getCourseId());
            if (course != null) {
                vo.setCourseName(course.getName());
            }
        }
        List<String> terms = tokenizer.tokenize(logRow.getNormalizedQuestion());
        List<CitationRow> rows = qaCitationMapper.selectRowsByLogId(logRow.getId());
        List<PassageVO> passages = new ArrayList<>();
        for (CitationRow row : rows) {
            PassageVO passage = new PassageVO();
            passage.setChunkId(row.getChunkId());
            passage.setDocumentId(row.getDocumentId());
            passage.setDocumentTitle(row.getDocumentTitle());
            passage.setCourseId(row.getCourseId());
            passage.setCourseName(row.getCourseName());
            passage.setPageNo(row.getPageNo());
            passage.setHeading(row.getHeading());
            passage.setSnippet(highlighter.highlight(row.getContent(), terms));
            passage.setScore(row.getScore() == null ? 0.0 : row.getScore());
            passages.add(passage);
        }
        vo.setPassages(passages);
        return vo;
    }

    private QaLog requireLog(Long logId) {
        QaLog logRow = qaLogMapper.selectById(logId);
        if (logRow == null) {
            throw BizException.notFound("Query history entry not found.");
        }
        return logRow;
    }

    private int elapsedMillis(long startNanos) {
        return (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private record FaqMatch(Faq faq, String matchType) {
    }
}
