package com.campus.qa.security;

import com.campus.qa.common.LoginUser;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.common.UserStatus;
import com.campus.qa.entity.SysUser;
import com.campus.qa.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Authenticates every /api/** request (except login) with a JJWT token and enforces
 * {@link RequireRole}. The user row is reloaded each request so role/status changes apply at once.
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    /** The file endpoint is opened in a browser tab, which cannot send a header, so it accepts ?token=. */
    private static final Pattern FILE_ENDPOINT = Pattern.compile("^/api/documents/\\d+/file$");

    private final JwtUtil jwtUtil;
    private final SysUserMapper userMapper;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        String token = resolveToken(request);
        if (token == null) {
            writeError(response, 401, "Please log in to continue.");
            return false;
        }

        Long userId;
        try {
            userId = jwtUtil.parseUserId(token);
        } catch (Exception e) {
            writeError(response, 401, "Your session is invalid or has expired. Please log in again.");
            return false;
        }

        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            writeError(response, 401, "Your account no longer exists. Please contact an administrator.");
            return false;
        }
        if (!UserStatus.ACTIVE.name().equals(user.getStatus())) {
            writeError(response, 401, "This account has been disabled. Please contact an administrator.");
            return false;
        }
        Role role = Role.parse(user.getRole());
        if (role == null) {
            writeError(response, 401, "Your account has an invalid role.");
            return false;
        }

        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getRealName(), role);
        UserContext.set(loginUser);

        RequireRole required = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequireRole.class);
        }
        if (required != null && Arrays.stream(required.value()).noneMatch(r -> r == role)) {
            UserContext.clear();
            writeError(response, 403, "You do not have permission to perform this action.");
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        if ("GET".equalsIgnoreCase(request.getMethod())
                && FILE_ENDPOINT.matcher(request.getRequestURI()).matches()) {
            String token = request.getParameter("token");
            return token == null || token.isBlank() ? null : token;
        }
        return null;
    }

    private void writeError(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(code);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), R.fail(code, message));
    }
}
