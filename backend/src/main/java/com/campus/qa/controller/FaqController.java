package com.campus.qa.controller;

import com.campus.qa.common.PageResult;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.FaqRequest;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.FaqService;
import com.campus.qa.vo.FaqVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/faqs")
@RequiredArgsConstructor
@RequireRole({Role.INSTRUCTOR, Role.ADMIN})
public class FaqController {

    private final FaqService faqService;

    @GetMapping
    public R<PageResult<FaqVO>> page(@RequestParam(required = false) Long courseId,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return R.ok(faqService.page(courseId, keyword, status, page, size, UserContext.require()));
    }

    @PostMapping
    public R<FaqVO> create(@RequestBody FaqRequest request) {
        return R.ok(faqService.create(request, UserContext.require()));
    }

    @PutMapping("/{id}")
    public R<FaqVO> update(@PathVariable Long id, @RequestBody FaqRequest request) {
        return R.ok(faqService.update(id, request, UserContext.require()));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        faqService.delete(id, UserContext.require());
        return R.ok();
    }
}
