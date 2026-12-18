package com.campus.qa.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.FaqStatus;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.PageResult;
import com.campus.qa.dto.FaqRequest;
import com.campus.qa.entity.Course;
import com.campus.qa.entity.Faq;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.mapper.FaqMapper;
import com.campus.qa.vo.FaqVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FaqService {

    private final FaqMapper faqMapper;
    private final CourseMapper courseMapper;
    private final AuditService auditService;

    public PageResult<FaqVO> page(Long courseId, String keyword, String status, int page, int size,
                                  LoginUser actor) {
        if (status != null && !status.isBlank() && !FaqStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or DISABLED.");
        }
        if (courseId != null) {
            Course course = requireCourse(courseId);
            if (!actor.isAdmin() && !course.getOwnerId().equals(actor.id())) {
                throw BizException.forbidden("You can only view FAQs for courses you own.");
            }
        }
        Long ownerScope = actor.isAdmin() ? null : actor.id();
        IPage<FaqVO> result = faqMapper.selectFaqPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)),
                ownerScope, courseId, status == null || status.isBlank() ? null : status, keyword);
        return PageResult.of(result);
    }

    @Transactional
    public FaqVO create(FaqRequest request, LoginUser actor) {
        if (request == null) {
            throw BizException.badRequest("FAQ details are required.");
        }
        Course course = requireManageableCourse(request.getCourseId(), actor);
        Faq faq = new Faq();
        faq.setCourseId(course.getId());
        faq.setQuestion(requireQuestion(request.getQuestion()));
        faq.setAnswer(requireAnswer(request.getAnswer()));
        faq.setKeywords(normalizeKeywords(request.getKeywords()));
        String status = request.getStatus() == null || request.getStatus().isBlank()
                ? FaqStatus.ACTIVE.name() : request.getStatus().trim();
        if (!FaqStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or DISABLED.");
        }
        faq.setStatus(status);
        faq.setHitCount(0);
        faq.setCreatedBy(actor.id());
        faqMapper.insert(faq);
        auditService.log(actor.id(), AuditModule.FAQ, AuditAction.CREATE, faq.getId(), null, snapshot(faq));
        return faqMapper.selectFaqVoById(faq.getId());
    }

    @Transactional
    public FaqVO update(Long id, FaqRequest request, LoginUser actor) {
        if (request == null) {
            throw BizException.badRequest("FAQ details are required.");
        }
        Faq faq = requireFaq(id);
        Course currentCourse = requireCourse(faq.getCourseId());
        assertCanManage(currentCourse, actor);
        Long targetCourseId = request.getCourseId() == null ? faq.getCourseId() : request.getCourseId();
        Course targetCourse = requireManageableCourse(targetCourseId, actor);

        Map<String, Object> before = snapshot(faq);
        faq.setCourseId(targetCourse.getId());
        faq.setQuestion(requireQuestion(request.getQuestion()));
        faq.setAnswer(requireAnswer(request.getAnswer()));
        faq.setKeywords(normalizeKeywords(request.getKeywords()));
        String status = request.getStatus() == null || request.getStatus().isBlank()
                ? faq.getStatus() : request.getStatus().trim();
        if (!FaqStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or DISABLED.");
        }
        faq.setStatus(status);
        faqMapper.updateById(faq);
        auditService.log(actor.id(), AuditModule.FAQ, AuditAction.UPDATE, id, before, snapshot(faq));
        return faqMapper.selectFaqVoById(id);
    }

    @Transactional
    public void delete(Long id, LoginUser actor) {
        Faq faq = requireFaq(id);
        assertCanManage(requireCourse(faq.getCourseId()), actor);
        Map<String, Object> before = snapshot(faq);
        faqMapper.deleteById(id);
        auditService.log(actor.id(), AuditModule.FAQ, AuditAction.DELETE, id, before, null);
    }

    private void assertCanManage(Course course, LoginUser actor) {
        if (!actor.isAdmin() && !course.getOwnerId().equals(actor.id())) {
            throw BizException.forbidden("You can only manage FAQs for courses you own.");
        }
    }

    private Course requireManageableCourse(Long courseId, LoginUser actor) {
        if (courseId == null) {
            throw BizException.badRequest("Course is required.");
        }
        Course course = requireCourse(courseId);
        assertCanManage(course, actor);
        return course;
    }

    private Course requireCourse(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw BizException.notFound("Course not found.");
        }
        return course;
    }

    private Faq requireFaq(Long id) {
        Faq faq = faqMapper.selectById(id);
        if (faq == null) {
            throw BizException.notFound("FAQ not found.");
        }
        return faq;
    }

    private String requireQuestion(String value) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest("Question is required.");
        }
        String question = value.trim();
        if (question.length() > 255) {
            throw BizException.badRequest("Question must be at most 255 characters.");
        }
        return question;
    }

    private String requireAnswer(String value) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest("Answer is required.");
        }
        return value.trim();
    }

    private String normalizeKeywords(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String keywords = value.trim();
        if (keywords.length() > 500) {
            throw BizException.badRequest("Keywords must be at most 500 characters.");
        }
        return keywords;
    }

    private Map<String, Object> snapshot(Faq faq) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", faq.getId());
        map.put("courseId", faq.getCourseId());
        map.put("question", faq.getQuestion());
        map.put("answer", faq.getAnswer());
        map.put("keywords", faq.getKeywords());
        map.put("hitCount", faq.getHitCount());
        map.put("status", faq.getStatus());
        map.put("createdBy", faq.getCreatedBy());
        return map;
    }
}
