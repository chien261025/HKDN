package com.wms.module.identity.security;

import com.wms.module.identity.entity.Permission;
import com.wms.module.identity.entity.Role;
import com.wms.module.identity.entity.User;
import com.wms.module.identity.repository.UserRepository;
import com.wms.module.identity.service.UserSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Bộ lọc kiểm tra JWT, trạng thái tài khoản (Active / Expiry), thu hồi phiên và nạp đầy đủ Roles + Permissions.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserSessionService userSessionService;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);

            if (jwtTokenProvider.validateToken(token)) {
                if (userSessionService.isTokenRevoked(token)) {
                    log.warn("[SECURITY] Yêu cầu bị chặn: JWT Token đã bị thu hồi từ xa!");
                    writeUnauthorized(response, "Phiên làm việc đã bị thu hồi hoặc đã hết hạn!");
                    return;
                }

                String username = jwtTokenProvider.getUsernameFromToken(token);

                Set<SimpleGrantedAuthority> authorities = new LinkedHashSet<>();
                Optional<User> userOpt = userRepository.findByUsername(username);
                if (userOpt.isEmpty()) {
                    writeUnauthorized(response, "Tài khoản không còn tồn tại!");
                    return;
                }

                User user = userOpt.get();
                if (Boolean.FALSE.equals(user.getIsActive())) {
                    writeUnauthorized(response, "Tài khoản đã bị khóa!");
                    return;
                }
                if (user.getExpiresAt() != null && user.getExpiresAt().isBefore(Instant.now())) {
                    writeUnauthorized(response, "Tài khoản đã hết hạn sử dụng!");
                    return;
                }
                if (Boolean.TRUE.equals(user.getMustChangePassword()) && !isPasswordChangeExemptUri(request.getRequestURI())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"success\":false,\"message\":\"Tài khoản bắt buộc phải đổi mật khẩu trước khi thực hiện thao tác!\",\"code\":403}");
                    return;
                }
                if (user.getRoles() != null) {
                    for (Role r : user.getRoles()) {
                        if (r.getName() != null && !r.getName().isBlank()) {
                            String normalized = r.getName().startsWith("ROLE_") ? r.getName() : "ROLE_" + r.getName();
                            authorities.add(new SimpleGrantedAuthority(normalized));
                        }
                        if (r.getPermissions() != null) {
                            for (Permission p : r.getPermissions()) {
                                if (p.getCode() != null && !p.getCode().isBlank()
                                        && RbacPolicy.isAllowedForRole(r.getName(), p.getCode())) {
                                    authorities.add(new SimpleGrantedAuthority(p.getCode()));
                                }
                            }
                        }
                    }
                }

                if (authorities.isEmpty()) {
                    writeUnauthorized(response, "Tài khoản chưa được phân quyền hợp lệ!");
                    return;
                }

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(username, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPasswordChangeExemptUri(String uri) {
        if (uri == null) return false;
        String clean = uri.startsWith("/api/v1/") ? uri.substring(7)
                : (uri.startsWith("/api/") ? uri.substring(4) : uri);
        return clean.startsWith("/auth/")
                || clean.equals("/users/change-password")
                || clean.startsWith("/users/me");
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\",\"code\":401}");
    }
}
