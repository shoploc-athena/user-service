package com.shoploc.user.security;

import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Runs after the JWT has been checked. A token with the claim pwd_change_required
 * only gives access to POST /api/users/me/password; every other call gets 403 PASSWORD_CHANGE_REQUIRED.
 * Not a Spring bean on purpose: it is added only to the security chain (see SecurityConfig).
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    public static final String CHANGE_PASSWORD_PATH = "/api/users/me/password";

    // Fixed text, so we write it directly instead of using a JSON library.
    private static final String BODY = """
            {"type":"about:blank","title":"Forbidden","status":403,\
            "detail":"The password must be changed before any other action","code":"PASSWORD_CHANGE_REQUIRED"}""";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (mustChangePassword() && !isChangePasswordCall(request)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(BODY);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean mustChangePassword() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken jwtAuth
                && Boolean.TRUE.equals(jwtAuth.getToken().getClaimAsBoolean(JwtService.PASSWORD_CHANGE_REQUIRED_CLAIM));
    }

    private static boolean isChangePasswordCall(HttpServletRequest request) {
        // Path without the context path (e.g. "/user" if the service is ever deployed under a prefix).
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return "POST".equals(request.getMethod()) && CHANGE_PASSWORD_PATH.equals(path);
    }
}
