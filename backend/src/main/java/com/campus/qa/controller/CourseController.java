package com.campus.qa.controller;

import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.CourseRequest;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.CourseService;
import com.campus.qa.vo.CourseOptionVO;
import com.campus.qa.vo.CourseVO;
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

import java.util.List;

@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @GetMapping
    public R<List<CourseVO>> list(@RequestParam(required = false) String keyword) {
        return R.ok(courseService.listActive(keyword));
    }

    @GetMapping("/options")
    public R<List<CourseOptionVO>> options() {
        return R.ok(courseService.options());
    }

    @GetMapping("/mine")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<List<CourseVO>> mine() {
        return R.ok(courseService.mine(UserContext.require()));
    }

    @GetMapping("/admin")
    @RequireRole(Role.ADMIN)
    public R<List<CourseVO>> adminList(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String status) {
        return R.ok(courseService.adminList(keyword, status));
    }

    @PostMapping
    @RequireRole(Role.ADMIN)
    public R<CourseVO> create(@RequestBody CourseRequest request) {
        return R.ok(courseService.create(request, UserContext.require()));
    }

    @PutMapping("/{id}")
    @RequireRole(Role.ADMIN)
    public R<CourseVO> update(@PathVariable Long id, @RequestBody CourseRequest request) {
        return R.ok(courseService.update(id, request, UserContext.require()));
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.ADMIN)
    public R<Void> delete(@PathVariable Long id) {
        courseService.delete(id, UserContext.require());
        return R.ok();
    }
}
