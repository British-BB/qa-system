package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.entity.QaLog;
import com.campus.qa.vo.DailyCountVO;
import com.campus.qa.vo.ExportRow;
import com.campus.qa.vo.QaHistoryItemVO;
import com.campus.qa.vo.SourceCountVO;
import com.campus.qa.vo.TopDocumentVO;
import com.campus.qa.vo.TopQuestionVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface QaLogMapper extends BaseMapper<QaLog> {

    @Select("""
            SELECT l.id, l.question, l.answer_text AS answer, l.answer_source, l.mode, l.course_id,
                   co.name AS course_name, l.passage_count, l.latency_ms, l.retrieval_score,
                   l.feedback, l.created_at
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            WHERE l.user_id = #{userId}
            ORDER BY l.created_at DESC, l.id DESC
            """)
    IPage<QaHistoryItemVO> selectHistoryPage(Page<QaHistoryItemVO> page, @Param("userId") Long userId);

    /**
     * CR-5A: questions that students explicitly rated "Not helpful". Instructors are scoped to
     * courses they own; administrators (ownerId null) see every course.
     */
    @Select("""
            <script>
            SELECT l.id, l.question, l.answer_text AS answer, l.answer_source, l.mode, l.course_id,
                   co.name AS course_name, l.passage_count, l.latency_ms, l.retrieval_score,
                   l.feedback, l.created_at
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            WHERE l.feedback = #{feedback}
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
            ORDER BY l.created_at DESC, l.id DESC
            </script>
            """)
    IPage<QaHistoryItemVO> selectLowSatisfactionPage(Page<QaHistoryItemVO> page,
                                                     @Param("ownerId") Long ownerId,
                                                     @Param("courseId") Long courseId,
                                                     @Param("feedback") String feedback);

    // ---------------------------------------------------------------- statistics

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            </script>
            """)
    long countQuestions(@Param("ownerId") Long ownerId,
                        @Param("courseId") Long courseId,
                        @Param("from") LocalDateTime from,
                        @Param("to") LocalDateTime to);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            WHERE 1 = 1
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
              AND l.feedback = #{feedback}
            </script>
            """)
    long countByFeedback(@Param("ownerId") Long ownerId,
                         @Param("courseId") Long courseId,
                         @Param("from") LocalDateTime from,
                         @Param("to") LocalDateTime to,
                         @Param("feedback") String feedback);

    @Select("""
            <script>
            SELECT l.answer_source AS answer_source, COUNT(*) AS question_count
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            GROUP BY l.answer_source
            </script>
            """)
    List<SourceCountVO> countByAnswerSource(@Param("ownerId") Long ownerId,
                                            @Param("courseId") Long courseId,
                                            @Param("from") LocalDateTime from,
                                            @Param("to") LocalDateTime to);

    @Select("""
            <script>
            SELECT DATE_FORMAT(l.created_at, '%Y-%m-%d') AS day, COUNT(*) AS question_count
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            GROUP BY DATE_FORMAT(l.created_at, '%Y-%m-%d')
            ORDER BY day
            </script>
            """)
    List<DailyCountVO> countByDay(@Param("ownerId") Long ownerId,
                                  @Param("courseId") Long courseId,
                                  @Param("from") LocalDateTime from,
                                  @Param("to") LocalDateTime to);

    /** Median latency computed in SQL with window functions; NULL when there are no rows. */
    @Select("""
            <script>
            SELECT AVG(t.latency_ms)
            FROM (
              SELECT l.latency_ms,
                     ROW_NUMBER() OVER (ORDER BY l.latency_ms) AS rn,
                     COUNT(*) OVER () AS cnt
              FROM qa_log l
              LEFT JOIN course co ON co.id = l.course_id
              <where>
                <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
                <if test="courseId != null">AND l.course_id = #{courseId}</if>
                <if test="from != null">AND l.created_at &gt;= #{from}</if>
                <if test="to != null">AND l.created_at &lt; #{to}</if>
              </where>
            ) t
            WHERE t.rn IN (FLOOR((t.cnt + 1) / 2), CEIL((t.cnt + 1) / 2))
            </script>
            """)
    Double selectMedianLatency(@Param("ownerId") Long ownerId,
                               @Param("courseId") Long courseId,
                               @Param("from") LocalDateTime from,
                               @Param("to") LocalDateTime to);

    @Select("""
            <script>
            SELECT MIN(l.question) AS question, l.normalized_question,
                   COUNT(*) AS question_count, MIN(l.id) AS log_id
            FROM qa_log l
            LEFT JOIN course co ON co.id = l.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            GROUP BY l.normalized_question
            ORDER BY question_count DESC, MAX(l.created_at) DESC
            LIMIT 10
            </script>
            """)
    List<TopQuestionVO> selectTopQuestions(@Param("ownerId") Long ownerId,
                                           @Param("courseId") Long courseId,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to);

    @Select("""
            <script>
            SELECT d.id AS document_id, d.title, co.name AS course_name, COUNT(*) AS citation_count
            FROM qa_citation qc
            JOIN qa_log l ON l.id = qc.qa_log_id
            JOIN doc_chunk c ON c.id = qc.chunk_id
            JOIN course_document d ON d.id = c.document_id
            JOIN course co ON co.id = d.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            GROUP BY d.id, d.title, co.name
            ORDER BY citation_count DESC
            LIMIT 10
            </script>
            """)
    List<TopDocumentVO> selectTopDocuments(@Param("ownerId") Long ownerId,
                                           @Param("courseId") Long courseId,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to);

    @Select("""
            <script>
            SELECT l.id, u.username, u.real_name, co.name AS course_name, l.question,
                   l.normalized_question, l.mode, l.answer_source, l.answer_text,
                   l.passage_count, l.latency_ms, l.feedback,
                   DATE_FORMAT(l.created_at, '%Y-%m-%d %H:%i:%s') AS created_at
            FROM qa_log l
            JOIN sys_user u ON u.id = l.user_id
            LEFT JOIN course co ON co.id = l.course_id
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND l.course_id = #{courseId}</if>
              <if test="from != null">AND l.created_at &gt;= #{from}</if>
              <if test="to != null">AND l.created_at &lt; #{to}</if>
            </where>
            ORDER BY l.id
            </script>
            """)
    List<ExportRow> selectExportRows(@Param("ownerId") Long ownerId,
                                     @Param("courseId") Long courseId,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to);
}
