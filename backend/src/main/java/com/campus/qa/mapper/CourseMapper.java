package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.qa.entity.Course;
import com.campus.qa.vo.CourseOptionVO;
import com.campus.qa.vo.CourseVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CourseMapper extends BaseMapper<Course> {

    @Select("""
            <script>
            SELECT c.id, c.code, c.name, c.description, c.owner_id, u.real_name AS owner_name,
                   c.status, c.created_at,
                   (SELECT COUNT(*) FROM course_document d WHERE d.course_id = c.id) AS document_count
            FROM course c
            JOIN sys_user u ON u.id = c.owner_id
            <where>
              <if test="status != null and status != ''">AND c.status = #{status}</if>
              <if test="ownerId != null">AND c.owner_id = #{ownerId}</if>
              <if test="keyword != null and keyword != ''">
                AND (c.code LIKE CONCAT('%', #{keyword}, '%') OR c.name LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </where>
            ORDER BY c.code
            </script>
            """)
    List<CourseVO> selectVoList(@Param("status") String status,
                                @Param("ownerId") Long ownerId,
                                @Param("keyword") String keyword);

    @Select("""
            SELECT c.id, c.code, c.name, c.description, c.owner_id, u.real_name AS owner_name,
                   c.status, c.created_at,
                   (SELECT COUNT(*) FROM course_document d WHERE d.course_id = c.id) AS document_count
            FROM course c
            JOIN sys_user u ON u.id = c.owner_id
            WHERE c.id = #{id}
            """)
    CourseVO selectVoById(@Param("id") Long id);

    @Select("SELECT id, code, name FROM course WHERE status = #{status} ORDER BY code")
    List<CourseOptionVO> selectOptions(@Param("status") String status);
}
