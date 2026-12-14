package com.campusconnect.servlet;

import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** POST /api/logout -> destroys the session. */
@WebServlet("/api/logout")
public class LogoutServlet extends ApiServlet {
    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        Http.json(resp, 200, Json.obj("ok", true));
    }
}
