package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.CourseStatus;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.Role;
import com.campus.qa.dto.CourseRequest;
import com.campus.qa.entity.Course;
import com.campus.qa.entity.SysUser;
import com.campus.qa.mapper.CourseDocumentMapper;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.mapper.SysUserMapper;
import com.campus.qa.vo.CourseOptionVO;
import com.campus.qa.vo.CourseVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CourseService {

    private final CourseMapper courseMapper;
    private final CourseDocumentMapper documentMapper;
    private final SysUserMapper userMapper;
    private final AuditService auditService;

    public List<CourseVO> listActive(String keyword) {
        return courseMapper.selectVoList(CourseStatus.ACTIVE.name(), null, keyword);
    }

    public List<CourseOptionVO> options() {
        return courseMapper.selectOptions(CourseStatus.ACTIVE.name());
    }

    public List<CourseVO> mine(LoginUser actor) {
        if (actor.isAdmin()) {
            return courseMapper.selectVoList(null, null, null);
        }
        return courseMapper.selectVoList(null, actor.id(), null);
    }

    public List<CourseVO> adminList(String keyword, String status) {
        if (status != null && !status.isBlank() && !CourseStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or INACTIVE.");
        }
        return courseMapper.selectVoList(status == null || status.isBlank() ? null : status, null, keyword);
    }

    @Transactional
    public CourseVO create(CourseRequest request, LoginUser actor) {
        Course course = new Course();
        applyRequest(course, request);
        if (courseMapper.selectCount(new LambdaQueryWrapper<Course>().eq(Course::getCode, course.getCode())) > 0) {
            throw BizException.badRequest("Course code already exists.");
        }
        courseMapper.insert(course);
        Map<String, Object> after = snapshot(course);
        after.put("ownerName", ownerName(course.getOwnerId()));
        auditService.log(actor.id(), AuditModule.COURSE, AuditAction.CREATE, course.getId(), null, after);
        return toVo(course.getId());
    }

    @Transactional
    public CourseVO update(Long id, CourseRequest request, LoginUser actor) {
        Course course = requireCourse(id);
        Map<String, Object> before = snapshot(course);
        applyRequest(course, request);
        if (courseMapper.selectCount(new LambdaQueryWrapper<Course>()
                .eq(Course::getCode, course.getCode()).ne(Course::getId, id)) > 0) {
            throw BizException.badRequest("Course code already exists.");
        }
        courseMapper.updateById(course);
        Map<String, Object> after = snapshot(course);
        after.put("ownerName", ownerName(course.getOwnerId()));
        auditService.log(actor.id(), AuditModule.COURSE, AuditAction.UPDATE, id, before, after);
        return toVo(id);
    }

    @Transactional
    public void delete(Long id, LoginUser actor) {
        Course course = requireCourse(id);
        long documents = documentMapper.countByCourseId(id);
        if (documents > 0) {
            throw BizException.badRequest("This course still has " + documents
                    + " document(s). Delete or move them before deleting the course.");
        }
        Map<String, Object> before = snapshot(course);
        before.put("ownerName", ownerName(course.getOwnerId()));
        courseMapper.deleteById(id);
        auditService.log(actor.id(), AuditModule.COURSE, AuditAction.DELETE, id, before, null);
    }

    private void applyRequest(Course course, CourseRequest request) {
        if (request == null) {
            throw BizException.badRequest("Course details are required.");
        }
        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (code.isEmpty() || code.length() > 30) {
            throw BizException.badRequest("Course code is required and must be at most 30 characters.");
        }
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty() || name.length() > 120) {
            throw BizException.badRequest("Course name is required and must be at most 120 characters.");
        }
        String description = request.getDescription() == null ? null : request.getDescription().trim();
        if (description != null && description.length() > 500) {
            throw BizException.badRequest("Description must be at most 500 characters.");
        }
        if (request.getOwnerId() == null) {
            throw BizException.badRequest("Course owner is required.");
        }
        SysUser owner = userMapper.selectById(request.getOwnerId());
        if (owner == null) {
            throw BizException.badRequest("Course owner does not exist.");
        }
        Role ownerRole = Role.parse(owner.getRole());
        if (ownerRole != Role.INSTRUCTOR && ownerRole != Role.ADMIN) {
            throw BizException.badRequest("Course owner must be an instructor or an administrator.");
        }
        String status = request.getStatus() == null || request.getStatus().isBlank()
                ? CourseStatus.ACTIVE.name() : request.getStatus().trim();
        if (!CourseStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or INACTIVE.");
        }
        course.setCode(code);
        course.setName(name);
        course.setDescription(description);
        course.setOwnerId(request.getOwnerId());
        course.setStatus(status);
    }

    private Course requireCourse(Long id) {
        Course course = courseMapper.selectById(id);
        if (course == null) {
            throw BizException.notFound("Course not found.");
        }
        return course;
    }

    private CourseVO toVo(Long id) {
        CourseVO vo = courseMapper.selectVoById(id);
        if (vo == null) {
            throw BizException.notFound("Course not found.");
        }
        return vo;
    }

    private String ownerName(Long ownerId) {
        SysUser owner = userMapper.selectById(ownerId);
        return owner == null ? null : owner.getRealName();
    }

    private Map<String, Object> snapshot(Course course) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", course.getId());
        map.put("code", course.getCode());
        map.put("name", course.getName());
        map.put("description", course.getDescription());
        map.put("ownerId", course.getOwnerId());
        map.put("status", course.getStatus());
        return map;
    }
}
