package com.campusconnect.servlet;

import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import com.campusconnect.util.PasswordUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.SQLException;

/** POST /api/register  (name, email, role, password) -> creates a student or teacher account. */
@WebServlet("/api/register")
public class RegisterServlet extends ApiServlet {

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String name = Http.param(req, "name");
        String email = Http.param(req, "email").toLowerCase();
        String role = Http.param(req, "role");
        String password = req.getParameter("password");

        if (name.isEmpty() || email.isEmpty() || role.isEmpty() || password == null || password.isEmpty()) {
            throw new ApiException(400, "Please fill all fields.");
        }
        if (name.length() > 100 || email.length() > 120) {
            throw new ApiException(400, "Name or email is too long.");
        }
        if (!Http.EMAIL.matcher(email).matches()) {
            throw new ApiException(400, "Please enter a valid email address.");
        }
        if (!role.equals("student") && !role.equals("teacher")) { // admins are created by seed/DB only
            throw new ApiException(400, "Role must be student or teacher.");
        }
        if (password.length() < 8 || password.length() > 100
                || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new ApiException(400, "Password must have at least 8 characters, with letters and numbers.");
        }

        try {
            Db.insert("INSERT INTO Users (name, email, password, role) VALUES (?, ?, ?, ?)",
                    name, email, PasswordUtil.hash(password), role);
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState())) { // duplicate e-mail (UNIQUE constraint)
                throw new ApiException(409, "An account with this email already exists.");
            }
            throw e;
        }
        Http.json(resp, 201, Json.obj("ok", true, "message", "Account created. You can log in now."));
    }
}
