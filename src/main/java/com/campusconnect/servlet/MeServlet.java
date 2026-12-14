package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** GET /api/me -> the logged-in user (the browser asks this on every dashboard page). */
@WebServlet("/api/me")
public class MeServlet extends ApiServlet {
    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        Http.json(resp, 200, Json.obj("ok", true, "user", user.toMap()));
    }
}
