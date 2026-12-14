package com.campusconnect.model;

import com.campusconnect.util.Json;
import java.io.Serializable;
import java.util.Map;

/** The logged-in user, stored in the HttpSession under the attribute name "user". */
public record SessionUser(int id, String name, String email, String role) implements Serializable {

    /** Dashboard page (inside /pages/) that belongs to this role. */
    public String dashboard() {
        return switch (role) {
            case "admin" -> "admin-dashboard.html";
            case "teacher" -> "teacher-dashboard.html";
            default -> "student-dashboard.html";
        };
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "name", name, "email", email, "role", role);
    }
}
