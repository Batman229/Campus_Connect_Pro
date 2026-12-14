package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import com.campusconnect.websocket.NotificationHub;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * POST /api/submissions         (student) assignmentId, notes, file(optional) -> submit / re-submit work
 * GET  /api/submissions         (teacher/admin) list student submissions
 * GET  /api/submissions/file?id (owner student, course teacher, admin) download the uploaded file
 * POST /api/submissions/grade   (teacher/admin) id -> mark as graded
 */
@WebServlet({"/api/submissions", "/api/submissions/*"})
@MultipartConfig(maxFileSize = 5 * 1024 * 1024, maxRequestSize = 6 * 1024 * 1024)
public class SubmissionsServlet extends ApiServlet {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "txt", "md", "zip", "png", "jpg", "jpeg", "ppt", "pptx",
            "sql", "java", "html", "css", "js");

    /** Uploaded files are stored OUTSIDE the web folder so they can never be executed or served directly. */
    private static Path uploadDir() {
        String configured = System.getenv("UPLOAD_DIR");
        Path dir = (configured != null && !configured.isBlank())
                ? Paths.get(configured)
                : Paths.get(System.getProperty("user.home"), "campusconnect-uploads");
        return dir.toAbsolutePath().normalize();
    }

    // ------------------------------------------------------------------ GET
    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String path = req.getPathInfo();
        if ("/file".equals(path)) {
            download(req, resp);
            return;
        }
        if (path != null) {
            throw new ApiException(404, "Not found.");
        }
        SessionUser user = Http.require(req, "teacher", "admin");
        List<Map<String, Object>> rows = Db.query(
                "SELECT s.submission_id AS id, a.assignment_id AS assignmentId, a.title AS assignmentTitle, "
                        + "c.course_name AS courseName, st.name AS studentName, s.submission_notes AS notes, "
                        + "s.file_path AS filePath, s.status, s.submitted_at AS submittedAt "
                        + "FROM Submissions s "
                        + "JOIN Assignments a ON a.assignment_id = s.assignment_id "
                        + "JOIN Courses c ON c.course_id = a.course_id "
                        + "JOIN Users st ON st.user_id = s.student_id "
                        + "WHERE (? = 'admin' OR c.teacher_id = ?) "
                        + "ORDER BY s.submitted_at DESC LIMIT 50", user.role(), user.id());
        for (Map<String, Object> row : rows) {
            String stored = (String) row.remove("filePath");
            row.put("fileName", stored == null ? null : displayName(stored));
        }
        Http.json(resp, 200, Json.obj("ok", true, "submissions", rows));
    }

    private void download(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        int id = Http.intParam(req, "id");
        Map<String, Object> row = Db.queryOne(
                "SELECT s.file_path, s.student_id, c.teacher_id FROM Submissions s "
                        + "JOIN Assignments a ON a.assignment_id = s.assignment_id "
                        + "JOIN Courses c ON c.course_id = a.course_id WHERE s.submission_id = ?", id);
        if (row == null || row.get("file_path") == null) {
            throw new ApiException(404, "File not found.");
        }
        boolean allowed = user.role().equals("admin")
                || ((Number) row.get("student_id")).intValue() == user.id()
                || ((Number) row.get("teacher_id")).intValue() == user.id();
        if (!allowed) {
            throw new ApiException(403, "You do not have permission to download this file.");
        }
        String stored = (String) row.get("file_path");
        Path base = uploadDir();
        Path file = base.resolve(stored).normalize();
        if (!file.startsWith(base) || !Files.isRegularFile(file)) { // blocks path traversal
            throw new ApiException(404, "File not found.");
        }
        resp.setContentType("application/octet-stream");
        resp.setHeader("Content-Disposition", "attachment; filename=\"" + displayName(stored) + "\"");
        resp.setContentLengthLong(Files.size(file));
        Files.copy(file, resp.getOutputStream());
    }

    // ----------------------------------------------------------------- POST
    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String path = req.getPathInfo();
        if ("/grade".equals(path)) {
            grade(req, resp);
        } else if (path == null) {
            submit(req, resp);
        } else {
            throw new ApiException(404, "Not found.");
        }
    }

    private void submit(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req, "student");
        int assignmentId = Http.intParam(req, "assignmentId");
        String notes = Http.param(req, "notes");

        if (assignmentId <= 0 || notes.isEmpty()) {
            throw new ApiException(400, "Please choose an assignment and enter submission notes.");
        }
        if (notes.length() > 2000) {
            throw new ApiException(400, "Submission notes are too long (max 2000 characters).");
        }

        Map<String, Object> assignment = Db.queryOne(
                "SELECT a.title, c.teacher_id FROM Assignments a "
                        + "JOIN Courses c ON c.course_id = a.course_id "
                        + "JOIN Enrollments e ON e.course_id = c.course_id AND e.student_id = ? "
                        + "WHERE a.assignment_id = ?", user.id(), assignmentId);
        if (assignment == null) {
            throw new ApiException(403, "You are not enrolled in the course of this assignment.");
        }

        String storedName = null;
        Part file = req.getPart("file");
        if (file != null && file.getSize() > 0) {
            String original = file.getSubmittedFileName() == null ? "upload" : file.getSubmittedFileName();
            original = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
            String safe = original.replaceAll("[^A-Za-z0-9._-]", "_");
            int dot = safe.lastIndexOf('.');
            String ext = dot >= 0 ? safe.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                throw new ApiException(400, "File type not allowed. Allowed: " + String.join(", ", ALLOWED_EXTENSIONS) + ".");
            }
            if (safe.length() > 120) {
                safe = safe.substring(safe.length() - 120);
            }
            storedName = UUID.randomUUID() + "_" + safe;
            Path dir = uploadDir();
            Files.createDirectories(dir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);
            }
        }

        Db.update("INSERT INTO Submissions (assignment_id, student_id, submission_notes, file_path, status) "
                        + "VALUES (?, ?, ?, ?, 'submitted') "
                        + "ON DUPLICATE KEY UPDATE submission_notes = VALUES(submission_notes), "
                        + "file_path = COALESCE(VALUES(file_path), file_path), status = 'submitted', "
                        + "submitted_at = CURRENT_TIMESTAMP",
                assignmentId, user.id(), notes, storedName);

        NotificationHub.toUser(((Number) assignment.get("teacher_id")).intValue(), Json.obj(
                "type", "submission", "title", "New submission",
                "message", user.name() + " submitted \"" + assignment.get("title") + "\""));

        Http.json(resp, 200, Json.obj("ok", true, "message", "Submitted \"" + assignment.get("title") + "\"."));
    }

    private void grade(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req, "teacher", "admin");
        int id = Http.intParam(req, "id");
        Map<String, Object> row = Db.queryOne(
                "SELECT s.student_id, a.title, c.teacher_id FROM Submissions s "
                        + "JOIN Assignments a ON a.assignment_id = s.assignment_id "
                        + "JOIN Courses c ON c.course_id = a.course_id WHERE s.submission_id = ?", id);
        if (row == null) {
            throw new ApiException(404, "Submission not found.");
        }
        if (!user.role().equals("admin") && ((Number) row.get("teacher_id")).intValue() != user.id()) {
            throw new ApiException(403, "You can only grade submissions of your own courses.");
        }
        Db.update("UPDATE Submissions SET status = 'graded' WHERE submission_id = ?", id);
        NotificationHub.toUser(((Number) row.get("student_id")).intValue(), Json.obj(
                "type", "graded", "title", "Assignment graded",
                "message", "\"" + row.get("title") + "\" has been reviewed."));
        Http.json(resp, 200, Json.obj("ok", true));
    }

    /** Removes the UUID prefix that was added when the file was stored. */
    private static String displayName(String stored) {
        int underscore = stored.indexOf('_');
        return underscore >= 0 ? stored.substring(underscore + 1) : stored;
    }
}
