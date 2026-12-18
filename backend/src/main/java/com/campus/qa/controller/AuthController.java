package com.campus.qa.controller;

import com.campus.qa.common.R;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.LoginRequest;
import com.campus.qa.dto.PasswordChangeRequest;
import com.campus.qa.service.AuthService;
import com.campus.qa.vo.LoginResponse;
import com.campus.qa.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public R<LoginResponse> login(@RequestBody LoginRequest request) {
        return R.ok(authService.login(request));
    }

    @GetMapping("/me")
    public R<UserVO> me() {
        return R.ok(authService.me(UserContext.require().id()));
    }

    @PutMapping("/password")
    public R<Void> changePassword(@RequestBody PasswordChangeRequest request) {
        authService.changePassword(UserContext.require().id(), request);
        return R.ok();
    }
}
