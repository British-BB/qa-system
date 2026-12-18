package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.UserStatus;
import com.campus.qa.dto.LoginRequest;
import com.campus.qa.dto.PasswordChangeRequest;
import com.campus.qa.entity.SysUser;
import com.campus.qa.mapper.SysUserMapper;
import com.campus.qa.security.JwtUtil;
import com.campus.qa.vo.LoginResponse;
import com.campus.qa.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuditService auditService;

    public LoginResponse login(LoginRequest request) {
        if (request == null || request.getUsername() == null || request.getUsername().isBlank()
                || request.getPassword() == null || request.getPassword().isEmpty()) {
            throw BizException.badRequest("Username and password are required.");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername().trim()));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw BizException.unauthorized("Invalid username or password.");
        }
        if (!UserStatus.ACTIVE.name().equals(user.getStatus())) {
            throw BizException.forbidden("This account has been disabled. Please contact an administrator.");
        }
        String token = jwtUtil.createToken(user);
        return new LoginResponse(token, UserService.toVo(user));
    }

    public UserVO me(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.unauthorized("Your account no longer exists.");
        }
        return UserService.toVo(user);
    }

    @Transactional
    public void changePassword(Long userId, PasswordChangeRequest request) {
        if (request == null || request.getOldPassword() == null || request.getNewPassword() == null) {
            throw BizException.badRequest("Both the old and the new password are required.");
        }
        String newPassword = request.getNewPassword();
        if (newPassword.length() < 6 || newPassword.length() > 32) {
            throw BizException.badRequest("New password must be between 6 and 32 characters.");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.unauthorized("Your account no longer exists.");
        }
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw BizException.badRequest("Old password is incorrect.");
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getPassword, passwordEncoder.encode(newPassword)));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("userId", userId);
        after.put("password", "changed");
        auditService.log(userId, AuditModule.USER, AuditAction.PASSWORD_CHANGE, userId, null, after);
    }
}
