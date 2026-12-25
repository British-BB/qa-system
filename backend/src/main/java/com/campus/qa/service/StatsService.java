package com.campus.qa.service;

import com.campus.qa.common.BizException;
import com.campus.qa.common.DocStatus;
import com.campus.qa.common.Feedback;
import com.campus.qa.common.LoginUser;
import com.campus.qa.entity.Course;
import com.campus.qa.mapper.CourseDocumentMapper;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.mapper.QaLogMapper;
import com.campus.qa.vo.DailyCountVO;
import com.campus.qa.vo.ExportRow;
import com.campus.qa.vo.SourceCountVO;
import com.campus.qa.vo.StatsOverviewVO;
import com.campus.qa.vo.StatusCountVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All numbers come from SQL aggregation (GROUP BY, window functions) — no table is loaded into
 * Java memory to be counted. An instructor is scoped to the courses they own; an admin sees all.
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final QaLogMapper qaLogMapper;
    private final CourseDocumentMapper documentMapper;
    private final CourseMapper courseMapper;

    public StatsOverviewVO overview(Long courseId, String fromDate, String toDate, LoginUser actor) {
        Scope scope = resolveScope(courseId, actor);
        LocalDateTime[] range = parseRange(fromDate, toDate);
        LocalDateTime from = range[0];
        LocalDateTime to = range[1];

        StatsOverviewVO vo = new StatsOverviewVO();

        List<StatusCountVO> rawCounts = documentMapper.countByStatus(scope.ownerId(), courseId);
        Map<String, Long> countByStatus = new LinkedHashMap<>();
        for (StatusCountVO count : rawCounts) {
            countByStatus.put(count.getStatus(), count.getDocumentCount());
        }
        List<StatusCountVO> statusCounts = new ArrayList<>();
        long totalDocuments = 0;
        long indexed = 0;
        long pending = 0;
        long failed = 0;
        for (DocStatus status : DocStatus.values()) {
            long count = countByStatus.getOrDefault(status.name(), 0L);
            StatusCountVO item = new StatusCountVO();
            item.setStatus(status.name());
            item.setDocumentCount(count);
            statusCounts.add(item);
            totalDocuments += count;
            if (status == DocStatus.INDEXED) {
                indexed = count;
            } else if (status == DocStatus.FAILED) {
                failed = count;
            } else {
                pending += count;
            }
        }
        vo.setDocumentsByStatus(statusCounts);
        vo.setTotalDocuments(totalDocuments);
        vo.setIndexedDocuments(indexed);
        vo.setPendingDocuments(pending);
        vo.setFailedDocuments(failed);
        vo.setChunkCount(documentMapper.sumChunks(scope.ownerId(), courseId));

        long totalQuestions = qaLogMapper.countQuestions(scope.ownerId(), courseId, from, to);
        vo.setTotalQuestions(totalQuestions);
        List<DailyCountVO> perDay = qaLogMapper.countByDay(scope.ownerId(), courseId, from, to);
        vo.setQuestionsByDay(perDay);

        List<SourceCountVO> sources = qaLogMapper.countByAnswerSource(scope.ownerId(), courseId, from, to);
        vo.setAnswerSources(sources);
        long faqCount = 0;
        long noneCount = 0;
        for (SourceCountVO source : sources) {
            if ("FAQ".equals(source.getAnswerSource())) {
                faqCount = source.getQuestionCount();
            } else if ("NONE".equals(source.getAnswerSource())) {
                noneCount = source.getQuestionCount();
            }
        }
        vo.setFaqHitRate(rate(faqCount, totalQuestions));
        vo.setNoResultRate(rate(noneCount, totalQuestions));

        // CR-5A (mid-term change): not-helpful count and rate use the same owner/course/date scope.
        long lowSatisfaction = qaLogMapper.countByFeedback(
                scope.ownerId(), courseId, from, to, Feedback.DOWN.name());
        vo.setLowSatisfactionCount(lowSatisfaction);
        vo.setLowSatisfactionRate(rate(lowSatisfaction, totalQuestions));

        Double median = qaLogMapper.selectMedianLatency(scope.ownerId(), courseId, from, to);
        vo.setMedianLatencyMs(median == null ? 0L : Math.round(median));
        vo.setTopQuestions(qaLogMapper.selectTopQuestions(scope.ownerId(), courseId, from, to));
        vo.setTopDocuments(qaLogMapper.selectTopDocuments(scope.ownerId(), courseId, from, to));
        return vo;
    }

    public List<ExportRow> exportRows(Long courseId, String fromDate, String toDate, LoginUser actor) {
        Scope scope = resolveScope(courseId, actor);
        LocalDateTime[] range = parseRange(fromDate, toDate);
        return qaLogMapper.selectExportRows(scope.ownerId(), courseId, range[0], range[1]);
    }

    private Scope resolveScope(Long courseId, LoginUser actor) {
        Long ownerId = actor.isInstructor() ? actor.id() : null;
        if (courseId != null) {
            Course course = courseMapper.selectById(courseId);
            if (course == null) {
                throw BizException.notFound("Course not found.");
            }
            if (ownerId != null && !course.getOwnerId().equals(ownerId)) {
                throw BizException.forbidden("You can only view statistics for your own courses.");
            }
        }
        return new Scope(ownerId);
    }

    private LocalDateTime[] parseRange(String fromDate, String toDate) {
        LocalDate from = parseDate(fromDate, "from");
        LocalDate to = parseDate(toDate, "to");
        if (from != null && to != null && from.isAfter(to)) {
            throw BizException.badRequest("'from' must not be after 'to'.");
        }
        LocalDateTime fromTime = from == null ? null : from.atStartOfDay();
        LocalDateTime toTime = to == null ? null : to.plusDays(1).atStartOfDay();
        return new LocalDateTime[]{fromTime, toTime};
    }

    private LocalDate parseDate(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw BizException.badRequest("Invalid '" + name + "' date. Use the yyyy-MM-dd format.");
        }
    }

    private double rate(long part, long total) {
        if (total == 0) {
            return 0.0;
        }
        return Math.round((double) part / total * 10000.0) / 10000.0;
    }

    private record Scope(Long ownerId) {
    }
}
