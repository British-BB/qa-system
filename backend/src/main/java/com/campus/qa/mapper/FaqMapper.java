package com.campus.qa.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.entity.Faq;
import com.campus.qa.vo.FaqVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FaqMapper extends BaseMapper<Faq> {

    String VO_COLUMNS = "f.id, f.course_id, co.name AS course_name, f.question, f.answer, f.keywords, "
            + "f.hit_count, f.status, f.created_by, u.real_name AS created_by_name, f.created_at, f.updated_at ";

    @Select("""
            <script>
            SELECT
            """ + VO_COLUMNS + """
            FROM faq f
            JOIN course co ON co.id = f.course_id
            JOIN sys_user u ON u.id = f.created_by
            <where>
              <if test="ownerId != null">AND co.owner_id = #{ownerId}</if>
              <if test="courseId != null">AND f.course_id = #{courseId}</if>
              <if test="status != null and status != ''">AND f.status = #{status}</if>
              <if test="keyword != null and keyword != ''">
                AND (f.question LIKE CONCAT('%', #{keyword}, '%')
                     OR f.answer LIKE CONCAT('%', #{keyword}, '%')
                     OR f.keywords LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </where>
            ORDER BY f.hit_count DESC, f.id DESC
            </script>
            """)
    IPage<FaqVO> selectFaqPage(Page<FaqVO> page,
                              @Param("ownerId") Long ownerId,
                              @Param("courseId") Long courseId,
                              @Param("status") String status,
                              @Param("keyword") String keyword);

    @Select("SELECT " + VO_COLUMNS + " FROM faq f "
            + "JOIN course co ON co.id = f.course_id JOIN sys_user u ON u.id = f.created_by "
            + "WHERE f.id = #{id}")
    FaqVO selectFaqVoById(@Param("id") Long id);
}
