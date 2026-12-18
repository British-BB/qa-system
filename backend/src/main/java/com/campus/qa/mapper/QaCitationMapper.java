package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.qa.entity.QaCitation;
import com.campus.qa.retrieval.CitationRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface QaCitationMapper extends BaseMapper<QaCitation> {

    @Delete("""
            DELETE qc FROM qa_citation qc
            JOIN doc_chunk c ON c.id = qc.chunk_id
            WHERE c.document_id = #{documentId}
            """)
    int deleteByChunkDocumentId(@Param("documentId") Long documentId);

    @Select("""
            SELECT c.id AS chunk_id, c.document_id, d.title AS document_title, d.course_id,
                   co.name AS course_name, c.page_no, c.heading, c.content, qc.rank_no, qc.score
            FROM qa_citation qc
            JOIN doc_chunk c ON c.id = qc.chunk_id
            JOIN course_document d ON d.id = c.document_id
            JOIN course co ON co.id = d.course_id
            WHERE qc.qa_log_id = #{logId}
            ORDER BY qc.rank_no
            """)
    List<CitationRow> selectRowsByLogId(@Param("logId") Long logId);
}
