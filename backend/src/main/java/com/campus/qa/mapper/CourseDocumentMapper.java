package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.entity.CourseDocument;
import com.campus.qa.vo.DocumentVO;
import com.campus.qa.vo.StatusCountVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CourseDocumentMapper extends BaseMapper<CourseDocument> {

    String VO_COLUMNS = "d.id, d.course_id, co.name AS course_name, d.uploader_id, u.real_name AS uploader_name, "
            + "d.title, d.original_name, d.file_type, d.size_bytes, d.page_count, d.status, d.parse_error, "
            + "d.chunk_count, d.checksum, d.visibility, d.created_at, d.updated_at ";

    @Select("""
            <script>
            SELECT
            """ + VO_COLUMNS + """
            FROM course_document d
            JOIN course co ON co.id = d.course_id
            JOIN sys_user u ON u.id = d.uploader_id
            <where>
              <if test="uploaderId != null">AND d.uploader_id = #{uploaderId}</if>
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
              <if test="status != null and status != ''">AND d.status = #{status}</if>
              <if test="keyword != null and keyword != ''">
                AND (d.title LIKE CONCAT('%', #{keyword}, '%') OR d.original_name LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </where>
            ORDER BY d.created_at DESC, d.id DESC
            </script>
            """)
    IPage<DocumentVO> selectVoPage(Page<DocumentVO> page,
                                   @Param("keyword") String keyword,
                                   @Param("status") String status,
                                   @Param("courseId") Long courseId,
                                   @Param("uploaderId") Long uploaderId);

    @Select("SELECT " + VO_COLUMNS + " FROM course_document d "
            + "JOIN course co ON co.id = d.course_id JOIN sys_user u ON u.id = d.uploader_id "
            + "WHERE d.id = #{id}")
    DocumentVO selectVoById(@Param("id") Long id);

    @Select("""
            <script>
            SELECT d.status AS status, COUNT(*) AS document_count
            FROM course_document d
            JOIN course c ON c.id = d.course_id
            <where>
              <if test="ownerId != null">AND c.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
            </where>
            GROUP BY d.status
            </script>
            """)
    List<StatusCountVO> countByStatus(@Param("ownerId") Long ownerId, @Param("courseId") Long courseId);

    @Select("""
            <script>
            SELECT COALESCE(SUM(d.chunk_count), 0)
            FROM course_document d
            JOIN course c ON c.id = d.course_id
            <where>
              <if test="ownerId != null">AND c.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND d.course_id = #{courseId}</if>
            </where>
            </script>
            """)
    long sumChunks(@Param("ownerId") Long ownerId, @Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM course_document WHERE course_id = #{courseId}")
    long countByCourseId(@Param("courseId") Long courseId);
}
