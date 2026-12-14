package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;

/**
 * GET  /api/courses                -> my courses (student: enrolled, teacher: taught, admin: all)
 * GET  /api/courses?scope=available -> (student) courses I have not enrolled in yet
 * POST /api/courses                -> (admin) create a course: name, description, teacherId
 */
@WebServlet("/api/courses")
public class CoursesServlet extends ApiServlet {

    private static final String SELECT = "SELECT c.course_id AS id, c.course_name AS name, c.description, "
            + "u.name AS teacherName, "
            + "(SELECT COUNT(*) FROM Assignments a WHERE a.course_id = c.course_id) AS assignmentCount, "
            + "(SELECT COUNT(*) FROM Enrollments e2 WHERE e2.course_id = c.course_id) AS studentCount "
            + "FROM Courses c JOIN Users u ON u.user_id = c.teacher_id ";

    @Override
    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req);
        String scope = Http.param(req, "scope");
        List<Map<String, Object>> rows;

        if ("available".equals(scope)) {
            Http.require(req, "student");
            rows = Db.query(SELECT + "WHERE c.course_id NOT IN "
                    + "(SELECT course_id FROM Enrollments WHERE student_id = ?) ORDER BY c.course_name", user.id());
        } else if (user.role().equals("student")) {
            rows = Db.query(SELECT + "JOIN Enrollments e ON e.course_id = c.course_id "
                    + "WHERE e.student_id = ? ORDER BY c.course_name", user.id());
        } else if (user.role().equals("teacher")) {
            rows = Db.query(SELECT + "WHERE c.teacher_id = ? ORDER BY c.course_name", user.id());
        } else {
            rows = Db.query(SELECT + "ORDER BY c.course_name");
        }
        Http.json(resp, 200, Json.obj("ok", true, "courses", rows));
    }

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Http.require(req, "admin");
        String name = Http.param(req, "name");
        String description = Http.param(req, "description");
        int teacherId = Http.intParam(req, "teacherId");

        if (name.isEmpty() || teacherId <= 0) {
            throw new ApiException(400, "Course name and instructor are required.");
        }
        if (name.length() > 120 || description.length() > 1000) {
            throw new ApiException(400, "Course name or description is too long.");
        }
        if (Db.queryOne("SELECT user_id FROM Users WHERE user_id = ? AND role = 'teacher'", teacherId) == null) {
            throw new ApiException(400, "Selected instructor does not exist.");
        }
        long id = Db.insert("INSERT INTO Courses (course_name, description, teacher_id) VALUES (?, ?, ?)",
                name, description.isEmpty() ? null : description, teacherId);
        Http.json(resp, 201, Json.obj("ok", true, "id", id));
    }
}
