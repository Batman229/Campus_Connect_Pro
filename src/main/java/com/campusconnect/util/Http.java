package com.campusconnect.util;

import com.campusconnect.model.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Small helpers shared by all servlets and filters. */
public final class Http {

    public static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private Http() {
    }

    public static void json(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.getWriter().write(Json.toJson(body));
    }

    public static void error(HttpServletResponse resp, int status, String message) throws IOException {
        json(resp, status, Json.obj("ok", false, "error", message));
    }

    /** The logged-in user of this request, or null. */
    public static SessionUser user(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object u = session.getAttribute("user");
        return (u instanceof SessionUser su) ? su : null;
    }

    /** Returns the user if logged in AND has one of the roles; otherwise throws ApiException(401/403). */
    public static SessionUser require(HttpServletRequest req, String... roles) {
        SessionUser u = user(req);
        if (u == null) {
            throw new ApiException(401, "Please log in.");
        }
        if (roles.length > 0 && !Arrays.asList(roles).contains(u.role())) {
            throw new ApiException(403, "You do not have permission to do this.");
        }
        return u;
    }

    /** Trimmed request parameter ("" when missing). */
    public static String param(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v == null ? "" : v.trim();
    }

    /** Integer request parameter (0 when missing or not a number). */
    public static int intParam(HttpServletRequest req, String name) {
        try {
            return Integer.parseInt(param(req, name));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
