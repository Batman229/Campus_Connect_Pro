package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import com.campusconnect.websocket.NotificationHub;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;

/**
 * Admin-only API.
 * GET  /api/admin/stats         -> system statistics
 * GET  /api/admin/users         -> all users
 * GET  /api/admin/teachers      -> teachers (for the "assign instructor" dropdown)
 * POST /api/admin/users/delete  -> userId
 */
@WebServlet("/api/admin/*")
public class AdminServlet extends ApiServlet {

    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Http.require(req, "admin");
        String path = String.valueOf(req.getPathInfo());
        switch (path) {
            case "/stats" -> {
                Map<String, Object> counts = Db.queryOne("SELECT "
                        + "(SELECT COUNT(*) FROM Users) AS users, "
                        + "(SELECT COUNT(*) FROM Courses) AS courses, "
                        + "(SELECT COUNT(*) FROM Events) AS events, "
                        + "(SELECT COUNT(*) FROM Submissions) AS submissions");
                counts.put("ok", true);
                counts.put("status", "Healthy"); // the database answered, so the system is up
                counts.put("liveConnections", NotificationHub.connectedCount());
                Http.json(resp, 200, counts);
            }
            case "/users" -> Http.json(resp, 200, Json.obj("ok", true, "users", Db.query(
                    "SELECT user_id AS id, name, email, role, created_at AS createdAt "
                            + "FROM Users ORDER BY user_id")));
            case "/teachers" -> Http.json(resp, 200, Json.obj("ok", true, "teachers", Db.query(
                    "SELECT user_id AS id, name FROM Users WHERE role = 'teacher' ORDER BY name")));
            default -> throw new ApiException(404, "Not found.");
        }
    }

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser admin = Http.require(req, "admin");
        if (!"/users/delete".equals(req.getPathInfo())) {
            throw new ApiException(404, "Not found.");
        }
        int userId = Http.intParam(req, "userId");
        if (userId == admin.id()) {
            throw new ApiException(400, "You cannot delete your own account.");
        }
        if (Db.update("DELETE FROM Users WHERE user_id = ?", userId) == 0) {
            throw new ApiException(404, "User not found.");
        }
        Http.json(resp, 200, Json.obj("ok", true));
    }
}
