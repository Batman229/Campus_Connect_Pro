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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * GET  /api/assignments -> student: assignments of enrolled courses + my submission status
 *                          teacher: assignments of my courses + how many were submitted
 *                          admin  : every assignment
 * POST /api/assignments -> (teacher/admin) create: courseId, title, description, deadline (yyyy-MM-dd)
 */
@WebServlet("/api/assignments")
public class AssignmentsServlet extends ApiServlet {

    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        List<Map<String, Object>> rows;

        if (user.role().equals("student")) {
            rows = Db.query("SELECT a.assignment_id AS id, a.title, a.description, c.course_name AS courseName, "
                    + "a.deadline, COALESCE(s.status, 'pending') AS status "
                    + "FROM Assignments a "
                    + "JOIN Courses c ON c.course_id = a.course_id "
                    + "JOIN Enrollments e ON e.course_id = c.course_id AND e.student_id = ? "
                    + "LEFT JOIN Submissions s ON s.assignment_id = a.assignment_id AND s.student_id = ? "
                    + "ORDER BY a.deadline", user.id(), user.id());
        } else {
            rows = Db.query("SELECT a.assignment_id AS id, a.title, a.description, c.course_name AS courseName, "
                    + "a.deadline, "
                    + "(SELECT COUNT(*) FROM Submissions s WHERE s.assignment_id = a.assignment_id) AS submissionCount, "
                    + "(SELECT COUNT(*) FROM Enrollments e WHERE e.course_id = c.course_id) AS studentCount "
                    + "FROM Assignments a JOIN Courses c ON c.course_id = a.course_id "
                    + "WHERE (? = 'admin' OR c.teacher_id = ?) ORDER BY a.deadline", user.role(), user.id());
        }
        Http.json(resp, 200, Json.obj("ok", true, "assignments", rows));
    }

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req, "teacher", "admin");
        int courseId = Http.intParam(req, "courseId");
        String title = Http.param(req, "title");
        String description = Http.param(req, "description");
        String deadlineText = Http.param(req, "deadline");

        if (courseId <= 0 || title.isEmpty() || deadlineText.isEmpty()) {
            throw new ApiException(400, "Course, title and deadline are required.");
        }
        if (title.length() > 150 || description.length() > 2000) {
            throw new ApiException(400, "Title or description is too long.");
        }
        LocalDateTime deadline;
        try {
            deadline = LocalDate.parse(deadlineText).atTime(23, 59);
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "Deadline must be a valid date.");
        }

        Map<String, Object> course = Db.queryOne(
                "SELECT course_name, teacher_id FROM Courses WHERE course_id = ?", courseId);
        if (course == null) {
            throw new ApiException(404, "Course not found.");
        }
        if (!user.role().equals("admin") && ((Number) course.get("teacher_id")).intValue() != user.id()) {
            throw new ApiException(403, "You can only create assignments for your own courses.");
        }

        long id = Db.insert("INSERT INTO Assignments (course_id, title, description, deadline) VALUES (?, ?, ?, ?)",
                courseId, title, description.isEmpty() ? null : description, deadline);

        // Live notification for students (WebSocket).
        NotificationHub.toRole("student", Json.obj("type", "assignment", "title", "New assignment",
                "message", title + " (" + course.get("course_name") + ")"));

        Http.json(resp, 201, Json.obj("ok", true, "id", id));
    }
}
