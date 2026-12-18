package com.campus.qa.controller;

import com.campus.qa.common.PageResult;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.StatusRequest;
import com.campus.qa.dto.UserCreateRequest;
import com.campus.qa.dto.UserUpdateRequest;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.UserService;
import com.campus.qa.vo.UserOptionVO;
import com.campus.qa.vo.UserVO;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/users")
@RequiredArgsConstructor
@RequireRole(Role.ADMIN)
public class UserController {

    private final UserService userService;

    @GetMapping
    public R<PageResult<UserVO>> page(@RequestParam(required = false) String role,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "10") int size) {
        return R.ok(userService.page(role, keyword, page, size));
    }

    @PostMapping
    public R<UserVO> create(@RequestBody UserCreateRequest request) {
        return R.ok(userService.create(request, UserContext.require()));
    }

    @PutMapping("/{id}")
    public R<UserVO> update(@PathVariable Long id, @RequestBody UserUpdateRequest request) {
        return R.ok(userService.update(id, request, UserContext.require()));
    }

    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id, @RequestBody StatusRequest request) {
        userService.updateStatus(id, request.getStatus(), UserContext.require());
        return R.ok();
    }

    @PutMapping("/{id}/reset-password")
    public R<Void> resetPassword(@PathVariable Long id) {
        userService.resetPassword(id, UserContext.require());
        return R.ok();
    }

    @GetMapping("/instructor-options")
    public R<List<UserOptionVO>> instructorOptions() {
        return R.ok(userService.instructorOptions());
    }
}
