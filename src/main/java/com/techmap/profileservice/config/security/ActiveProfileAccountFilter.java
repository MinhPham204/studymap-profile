package com.techmap.profileservice.config.security;

import com.techmap.profileservice.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Defense in depth for protected Profile endpoints reached without the Gateway. */
@Component
@RequiredArgsConstructor
public class ActiveProfileAccountFilter extends OncePerRequestFilter {
    private final UserRepository userRepository;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.endsWith("/internal/users/status")
                || path.endsWith("/users/forgot-password")
                || path.endsWith("/invitations/accept")
                || path.endsWith("/invitations/validate")
                || path.contains("/api-docs") || path.startsWith("/swagger-ui")
                || path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            chain.doFilter(request, response);
            return;
        }
        String userId = jwtAuthentication.getToken().getSubject();
        if (userId == null || userId.isBlank()) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Account status could not be verified");
            return;
        }
        boolean permitted;
        try {
            var user = userRepository.findByUserId(userId);
            permitted = user.isPresent()
                    ? "ACTIVE".equals(user.get().getStatus() == null ? null : user.get().getStatus().name())
                    : "/users/my-profile".equals(request.getServletPath());
        } catch (Exception unavailable) {
            response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value(), "Account status could not be verified");
            return;
        }
        if (!permitted) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Account is not active");
            return;
        }
        chain.doFilter(request, response);
    }
}
