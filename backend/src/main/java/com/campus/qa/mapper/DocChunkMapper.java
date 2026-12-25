package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.qa.entity.DocChunk;
import com.campus.qa.retrieval.PassageCandidate;
import com.campus.qa.vo.ChunkDetailVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DocChunkMapper extends BaseMapper<DocChunk> {

    @Insert("""
            <script>
            INSERT INTO doc_chunk (document_id, chunk_index, page_no, heading, content, char_count)
            VALUES
            <foreach collection="chunks" item="c" separator=",">
              (#{c.documentId}, #{c.chunkIndex}, #{c.pageNo}, #{c.heading}, #{c.content}, #{c.charCount})
            </foreach>
            </script>
            """)
    int insertBatch(@Param("chunks") List<DocChunk> chunks);

    @Delete("DELETE FROM doc_chunk WHERE document_id = #{documentId}")
    int deleteByDocumentId(@Param("documentId") Long documentId);

    /**
     * Step 1 of retrieval: MySQL ngram full-text candidates, scoped to INDEXED documents.
     * A private document is visible to its uploader and to an administrator (viewAllPrivate = 1).
     * CR-5B (mid-term change): the courseId clause here and in Step 2 keep retrieval inside one course.
     */
    @Select("""
            <script>
            SELECT c.id AS chunk_id, c.document_id, c.chunk_index, c.page_no, c.heading, c.content,
                   d.title AS document_title, d.course_id, co.name AS course_name,
                   MATCH(c.content, c.heading) AGAINST (#{query} IN BOOLEAN MODE) AS relevance
            FROM doc_chunk c
            JOIN course_document d ON d.id = c.document_id
            JOIN course co ON co.id = d.course_id
            WHERE d.status = #{status}
              AND (d.visibility = #{publicVisibility} OR d.uploader_id = #{viewerId} OR #{viewAllPrivate} = 1)
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
              AND MATCH(c.content, c.heading) AGAINST (#{query} IN BOOLEAN MODE) > 0
            ORDER BY relevance DESC
            LIMIT #{limit}
            </script>
            """)
    List<PassageCandidate> searchFulltext(@Param("query") String query,
                                          @Param("courseId") Long courseId,
                                          @Param("viewerId") Long viewerId,
                                          @Param("viewAllPrivate") int viewAllPrivate,
                                          @Param("status") String status,
                                          @Param("publicVisibility") String publicVisibility,
                                          @Param("limit") int limit);

    /**
     * Step 2: only runs when the full-text query returned zero rows. Correctness first:
     * a LIKE over the three longest terms also finds single-character CJK queries and terms
     * that the ngram tokenizer discards (stopwords, tokens shorter than ngram_token_size).
     */
    @Select("""
            <script>
            SELECT c.id AS chunk_id, c.document_id, c.chunk_index, c.page_no, c.heading, c.content,
                   d.title AS document_title, d.course_id, co.name AS course_name,
                   0 AS relevance
            FROM doc_chunk c
            JOIN course_document d ON d.id = c.document_id
            JOIN course co ON co.id = d.course_id
            WHERE d.status = #{status}
              AND (d.visibility = #{publicVisibility} OR d.uploader_id = #{viewerId} OR #{viewAllPrivate} = 1)
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
              AND (
                <foreach collection="terms" item="term" separator=" OR ">
                  LOWER(c.content) LIKE CONCAT('%', #{term}, '%')
                  OR LOWER(COALESCE(c.heading, '')) LIKE CONCAT('%', #{term}, '%')
                </foreach>
              )
            ORDER BY c.document_id, c.chunk_index
            LIMIT #{limit}
            </script>
            """)
    List<PassageCandidate> searchLike(@Param("terms") List<String> terms,
                                      @Param("courseId") Long courseId,
                                      @Param("viewerId") Long viewerId,
                                      @Param("viewAllPrivate") int viewAllPrivate,
                                      @Param("status") String status,
                                      @Param("publicVisibility") String publicVisibility,
                                      @Param("limit") int limit);

    @Select("""
            SELECT c.id, c.document_id, c.chunk_index, c.page_no, c.heading, c.content, c.char_count,
                   d.title AS document_title, co.name AS course_name, d.file_type
            FROM doc_chunk c
            JOIN course_document d ON d.id = c.document_id
            JOIN course co ON co.id = d.course_id
            WHERE c.id = #{chunkId}
            """)
    ChunkDetailVO selectChunkDetail(@Param("chunkId") Long chunkId);
}
