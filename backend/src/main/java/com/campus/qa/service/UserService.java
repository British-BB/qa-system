package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.PageResult;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserStatus;
import com.campus.qa.dto.UserCreateRequest;
import com.campus.qa.dto.UserUpdateRequest;
import com.campus.qa.entity.SysUser;
import com.campus.qa.mapper.SysUserMapper;
import com.campus.qa.vo.UserOptionVO;
import com.campus.qa.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{3,50}$");
    private static final String DEFAULT_PASSWORD = "123456";

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public PageResult<UserVO> page(String role, String keyword, int page, int size) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (role != null && !role.isBlank()) {
            Role parsedRole = Role.parse(role);
            if (parsedRole == null) {
                throw BizException.badRequest("Invalid role filter.");
            }
            wrapper.eq(SysUser::getRole, parsedRole.name());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or().like(SysUser::getRealName, kw)
                    .or().like(SysUser::getEmail, kw));
        }
        wrapper.orderByDesc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(normalizePage(page), normalizeSize(size)), wrapper);
        List<UserVO> list = result.getRecords().stream().map(UserService::toVo).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Transactional
    public UserVO create(UserCreateRequest request, LoginUser actor) {
        if (request == null) {
            throw BizException.badRequest("User details are required.");
        }
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw BizException.badRequest("Username must be 3-50 characters: letters, digits, dot, dash or underscore.");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)) > 0) {
            throw BizException.badRequest("Username already exists.");
        }
        Role role = Role.parse(request.getRole());
        if (role == null) {
            throw BizException.badRequest("Role must be STUDENT, INSTRUCTOR or ADMIN.");
        }
        String realName = requireRealName(request.getRealName());
        String email = normalizeEmail(request.getEmail());
        String rawPassword = request.getPassword() == null || request.getPassword().isBlank()
                ? DEFAULT_PASSWORD : request.getPassword();
        if (rawPassword.length() < 6 || rawPassword.length() > 32) {
            throw BizException.badRequest("Password must be between 6 and 32 characters.");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRealName(realName);
        user.setRole(role.name());
        user.setEmail(email);
        user.setStatus(UserStatus.ACTIVE.name());
        userMapper.insert(user);
        auditService.log(actor.id(), AuditModule.USER, AuditAction.CREATE, user.getId(), null, snapshot(user));
        return toVo(user);
    }

    @Transactional
    public UserVO update(Long id, UserUpdateRequest request, LoginUser actor) {
        if (request == null) {
            throw BizException.badRequest("User details are required.");
        }
        SysUser user = requireUser(id);
        Role role = Role.parse(request.getRole());
        if (role == null) {
            throw BizException.badRequest("Role must be STUDENT, INSTRUCTOR or ADMIN.");
        }
        if (user.getId().equals(actor.id()) && role != Role.ADMIN) {
            throw BizException.badRequest("You cannot change your own role.");
        }
        Map<String, Object> before = snapshot(user);
        user.setRealName(requireRealName(request.getRealName()));
        user.setRole(role.name());
        user.setEmail(normalizeEmail(request.getEmail()));
        userMapper.updateById(user);
        auditService.log(actor.id(), AuditModule.USER, AuditAction.UPDATE, user.getId(), before, snapshot(user));
        return toVo(user);
    }

    @Transactional
    public void updateStatus(Long id, String status, LoginUser actor) {
        if (!UserStatus.isValid(status)) {
            throw BizException.badRequest("Status must be ACTIVE or DISABLED.");
        }
        SysUser user = requireUser(id);
        if (user.getId().equals(actor.id()) && UserStatus.DISABLED.name().equals(status)) {
            throw BizException.badRequest("You cannot disable your own account.");
        }
        Map<String, Object> before = snapshot(user);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status));
        user.setStatus(status);
        auditService.log(actor.id(), AuditModule.USER, AuditAction.STATUS, id, before, snapshot(user));
    }

    @Transactional
    public void resetPassword(Long id, LoginUser actor) {
        SysUser user = requireUser(id);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getPassword, passwordEncoder.encode(DEFAULT_PASSWORD)));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("userId", user.getId());
        after.put("username", user.getUsername());
        after.put("password", "reset to 123456");
        auditService.log(actor.id(), AuditModule.USER, AuditAction.PASSWORD_RESET, id, null, after);
    }

    public List<UserOptionVO> instructorOptions() {
        List<SysUser> instructors = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, Role.INSTRUCTOR.name())
                .eq(SysUser::getStatus, UserStatus.ACTIVE.name())
                .orderByAsc(SysUser::getRealName));
        return instructors.stream().map(user -> {
            UserOptionVO vo = new UserOptionVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setRealName(user.getRealName());
            return vo;
        }).toList();
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("User not found.");
        }
        return user;
    }

    private String requireRealName(String value) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest("Real name is required.");
        }
        String name = value.trim();
        if (name.length() > 50) {
            throw BizException.badRequest("Real name must be at most 50 characters.");
        }
        return name;
    }

    private String normalizeEmail(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String email = value.trim();
        if (email.length() > 100 || !email.contains("@")) {
            throw BizException.badRequest("Please enter a valid e-mail address.");
        }
        return email;
    }

    private Map<String, Object> snapshot(SysUser user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("username", user.getUsername());
        map.put("realName", user.getRealName());
        map.put("role", user.getRole());
        map.put("email", user.getEmail());
        map.put("status", user.getStatus());
        return map;
    }

    public static UserVO toVo(SysUser user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setRole(user.getRole());
        vo.setEmail(user.getEmail());
        vo.setStatus(user.getStatus());
        vo.setCreatedAt(user.getCreatedAt());
        return vo;
    }

    private int normalizePage(int page) {
        return page < 1 ? 1 : page;
    }

    private int normalizeSize(int size) {
        if (size < 1) {
            return 10;
        }
        return Math.min(size, 100);
    }
}
