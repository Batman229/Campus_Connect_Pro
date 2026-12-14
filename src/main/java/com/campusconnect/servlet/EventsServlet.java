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
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * GET  /api/events          -> all events, with registration count and whether I registered
 * POST /api/events          -> (admin) create event: title, category, eventDate (yyyy-MM-ddTHH:mm), description
 * POST /api/events/register -> register the logged-in user for an event: eventId
 */
@WebServlet({"/api/events", "/api/events/*"})
public class EventsServlet extends ApiServlet {

    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        List<Map<String, Object>> rows = Db.query(
                "SELECT e.event_id AS id, e.title, e.category, e.event_date AS eventDate, e.description, "
                        + "(SELECT COUNT(*) FROM EventRegistrations r WHERE r.event_id = e.event_id) AS registrations, "
                        + "(SELECT COUNT(*) FROM EventRegistrations r WHERE r.event_id = e.event_id AND r.user_id = ?) AS registered "
                        + "FROM Events e ORDER BY e.event_date", user.id());
        Http.json(resp, 200, Json.obj("ok", true, "events", rows));
    }

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String path = req.getPathInfo();
        if ("/register".equals(path)) {
            register(req, resp);
        } else if (path == null) {
            create(req, resp);
        } else {
            throw new ApiException(404, "Not found.");
        }
    }

    private void register(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        int eventId = Http.intParam(req, "eventId");
        Map<String, Object> event = Db.queryOne("SELECT title FROM Events WHERE event_id = ?", eventId);
        if (event == null) {
            throw new ApiException(404, "Event not found.");
        }
        Db.update("INSERT IGNORE INTO EventRegistrations (event_id, user_id) VALUES (?, ?)", eventId, user.id());
        Http.json(resp, 200, Json.obj("ok", true, "message", "Registered for \"" + event.get("title") + "\"."));
    }

    private void create(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Http.require(req, "admin");
        String title = Http.param(req, "title");
        String category = Http.param(req, "category");
        String description = Http.param(req, "description");
        String dateText = Http.param(req, "eventDate");

        if (title.isEmpty() || dateText.isEmpty()) {
            throw new ApiException(400, "Event title and date are required.");
        }
        if (title.length() > 150 || description.length() > 1000) {
            throw new ApiException(400, "Title or description is too long.");
        }
        if (!category.equals("academic")) {
            category = "campus";
        }
        LocalDateTime when;
        try {
            when = LocalDateTime.parse(dateText);
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "Event date must be a valid date and time.");
        }
        long id = Db.insert("INSERT INTO Events (title, category, event_date, description, created_by) VALUES (?, ?, ?, ?, ?)",
                title, category, when, description.isEmpty() ? null : description, Http.user(req).id());

        NotificationHub.broadcast(Json.obj("type", "event", "title", "New event", "message", title));
        Http.json(resp, 201, Json.obj("ok", true, "id", id));
    }
}
