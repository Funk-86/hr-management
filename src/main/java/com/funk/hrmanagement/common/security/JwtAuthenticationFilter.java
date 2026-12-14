package com.funk.hrmanagement.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.util.JwtUtil;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.mapper.PermissionMapper;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final PermissionMapper permissionMapper;
    private final EmployeeMapper employeeMapper;
    private final SecurityContextRepository securityContextRepository =
            new RequestAttributeSecurityContextRepository();

    /**
     * SSE / 异步请求结束时 Tomcat 会二次 dispatch；默认 OncePerRequestFilter 会跳过，
     * 导致 SecurityContext 丢失 → Access Denied → 已提交的 event-stream 被掐断
     * （浏览器表现为 net::ERR_HTTP2_PROTOCOL_ERROR）。
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response); // 没 Token，交给 Security 判断要不要拦
            return;
        }

        try {
            Long userId = jwtUtil.getUserId(token);
            String username = jwtUtil.getUsername(token);
            String roleCode = jwtUtil.getRoleCode(token);

            User user = userMapper.selectById(userId);
            if (user == null || user.getStatus() == 0) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            // Token 必须携带登录角色，且用户仍拥有该角色
            if (roleCode == null || roleCode.isBlank()
                    || permissionMapper.countUserRole(userId, roleCode) <= 0) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            List<String> roles = List.of(roleCode);
            List<String> permissions = permissionMapper.selectPermCodesByUserIdAndRole(userId, roleCode);

            Long employeeId = user.getEmployeeId();
            Long deptId = null;
            if (employeeId != null) {
                Employee emp = employeeMapper.selectById(employeeId);
                deptId = emp != null ? emp.getDeptId() : null;
            }

            LoginUser loginUser = new LoginUser(userId, username);
            loginUser.setRoles(roles);
            loginUser.setPermissions(permissions);
            loginUser.setEmployeeId(employeeId);
            loginUser.setDeptId(deptId);

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            // 供异步 SSE dispatch 从 request attribute 恢复认证
            securityContextRepository.saveContext(context, request, response);
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request,response);
    }

    /**
     * 优先 Authorization: Bearer
     */
    private String resolveToken(HttpServletRequest request) {
        String authorizationHeader = request.getHeader("Authorization");
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            return authorizationHeader.substring(7);
        }
        return null;
    }
}
