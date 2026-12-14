package com.campusconnect.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Adds security response headers to every response.
 *  - Content-Security-Policy : only scripts/styles from our own origin run (blocks injected scripts, XSS).
 *  - X-Content-Type-Options  : browser must trust the declared content type.
 *  - X-Frame-Options / frame-ancestors : the site cannot be embedded in another site (clickjacking).
 *  - Referrer-Policy, Permissions-Policy : leak less information, disable unused browser features.
 * Same-Origin Policy (SOP) is enforced by the browser itself; this app has no CORS headers,
 * so other origins cannot read its API responses.
 */
@WebFilter(urlPatterns = "/*")
public class SecurityHeadersFilter implements Filter {

    private static final String CSP = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self'",
            "img-src 'self' data:",
            "connect-src 'self' ws: wss:",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        resp.setHeader("Content-Security-Policy", CSP);
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "DENY");
        resp.setHeader("Referrer-Policy", "same-origin");
        resp.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");

        if (req.getRequestURI().startsWith(req.getContextPath() + "/api/")) {
            resp.setHeader("Cache-Control", "no-store");
        }
        chain.doFilter(request, response);
    }
}
