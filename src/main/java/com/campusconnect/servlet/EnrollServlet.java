package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** POST /api/enroll (courseId) -> a student enrolls in a course. */
@WebServlet("/api/enroll")
public class EnrollServlet extends ApiServlet {
    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        SessionUser user = Http.require(req, "student");
        int courseId = Http.intParam(req, "courseId");
        if (courseId <= 0 || Db.queryOne("SELECT course_id FROM Courses WHERE course_id = ?", courseId) == null) {
            throw new ApiException(404, "Course not found.");
        }
        Db.update("INSERT IGNORE INTO Enrollments (student_id, course_id) VALUES (?, ?)", user.id(), courseId);
        Http.json(resp, 200, Json.obj("ok", true));
    }
}
