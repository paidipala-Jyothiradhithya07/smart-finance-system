package com.smartfinance.security;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";

    private final LoginAttemptLimiter limiter;

    public LoginRateLimitFilter(LoginAttemptLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && LOGIN_PATH.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String key = request.getRemoteAddr();

        long wait = limiter.retryAfterSeconds(key);
        if (wait > 0) {
            response.setHeader("Retry-After", String.valueOf(wait));
            SecurityErrorWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed login attempts. Try again in " + wait + " seconds.");
            return;
        }

        chain.doFilter(request, response);

        int status = response.getStatus();
        if (status == HttpServletResponse.SC_UNAUTHORIZED) {
            limiter.recordFailure(key);
        } else if (status == HttpServletResponse.SC_OK) {
            limiter.recordSuccess(key);
        }
    }
}