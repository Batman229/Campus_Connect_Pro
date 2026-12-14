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
import java.util.List;
import java.util.Map;

/**
 * GET  /api/announcements?category=all|academic|campus -> latest announcements (everyone)
 * POST /api/announcements (teacher/admin): message, title(optional), category(admin only)
 *      -> saved in MySQL and pushed live to every connected user through the WebSocket.
 */
@WebServlet("/api/announcements")
public class AnnouncementsServlet extends ApiServlet {

    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        String category = Http.param(req, "category");
        boolean filter = category.equals("academic") || category.equals("campus");

        List<Map<String, Object>> rows = Db.query(
                "SELECT n.announcement_id AS id, n.title, n.message, n.category, n.created_at AS createdAt, "
                        + "u.name AS author, (n.created_by = ?) AS mine "
                        + "FROM Announcements n LEFT JOIN Users u ON u.user_id = n.created_by "
                        + (filter ? "WHERE n.category = ? " : "")
                        + "ORDER BY n.created_at DESC, n.announcement_id DESC LIMIT 30",
                filter ? new Object[]{user.id(), category} : new Object[]{user.id()});
        Http.json(resp, 200, Json.obj("ok", true, "announcements", rows));
    }

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req, "teacher", "admin");
        String message = Http.param(req, "message");
        String title = Http.param(req, "title");
        String category = user.role().equals("admin") ? Http.param(req, "category") : "academic";

        if (message.isEmpty()) {
            throw new ApiException(400, "Announcement message is required.");
        }
        if (message.length() > 500 || title.length() > 150) {
            throw new ApiException(400, "Announcement is too long (message max 500 characters).");
        }
        if (!category.equals("academic") && !category.equals("campus")) {
            category = "campus";
        }
        if (title.isEmpty()) {
            title = user.role().equals("admin") ? "Announcement" : "Course Announcement";
        }

        long id = Db.insert("INSERT INTO Announcements (title, message, category, created_by) VALUES (?, ?, ?, ?)",
                title, message, category, user.id());

        NotificationHub.broadcast(Json.obj("type", "announcement", "title", title,
                "message", message, "category", category));

        Http.json(resp, 201, Json.obj("ok", true, "id", id));
    }
}
