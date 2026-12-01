package com.example.bookstore.security;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 401 = "who are you?"  (no token / bad token / expired token)
 * 403 = "I know who you are, but you're not allowed"  (wrong role)
 */
final class JsonSecurityErrorHandlers {

    private JsonSecurityErrorHandlers() {
    }

    static AuthenticationEntryPoint unauthorized() {
        return (request, response, ex) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            write(response, HttpStatus.UNAUTHORIZED, "Authentication required", request.getRequestURI());
        };
    }

    static AccessDeniedHandler forbidden() {
        return (request, response, ex) ->
                write(response, HttpStatus.FORBIDDEN, "You do not have permission to access this resource",
                        request.getRequestURI());
    }

    private static void write(HttpServletResponse response, HttpStatus status, String detail, String path)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"status":%d,"title":"%s","detail":"%s","instance":"%s"}"""
                .formatted(status.value(), status.getReasonPhrase(), detail, path.replace("\"", "")));
    }
}
