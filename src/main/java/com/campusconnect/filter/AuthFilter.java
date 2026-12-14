package com.campusconnect.filter;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.Http;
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
 * AUTHENTICATION + AUTHORIZATION gate.
 *  - /api/*   : must be logged in (except /api/login and /api/register) -> otherwise 401 JSON.
 *  - /pages/* : must be logged in (except login/register pages); dashboards are limited to their role.
 */
@WebFilter(urlPatterns = {"/api/*", "/pages/*"})
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String path = req.getRequestURI().substring(req.getContextPath().length());
        SessionUser user = Http.user(req);

        if (path.startsWith("/api/")) {
            boolean isPublic = path.equals("/api/login") || path.equals("/api/register");
            if (isPublic || user != null) {
                chain.doFilter(request, response);
            } else {
                Http.error(resp, 401, "Please log in.");
            }
            return;
        }

        // ---- HTML pages under /pages/ ----
        String page = path.substring(path.lastIndexOf('/') + 1);
        if (page.equals("login.html") || page.equals("register.html")) {
            chain.doFilter(request, response);
            return;
        }
        if (user == null) {
            resp.sendRedirect(req.getContextPath() + "/pages/login.html");
            return;
        }
        String requiredRole = switch (page) {
            case "student-dashboard.html" -> "student";
            case "teacher-dashboard.html" -> "teacher";
            case "admin-dashboard.html" -> "admin";
            default -> null; // courses.html, events.html: any logged-in user
        };
        if (requiredRole != null && !requiredRole.equals(user.role())) {
            resp.sendRedirect(req.getContextPath() + "/pages/" + user.dashboard());
            return;
        }
        // Do not let the browser cache protected pages (back button after logout).
        resp.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
