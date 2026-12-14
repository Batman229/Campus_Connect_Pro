package com.campusconnect.servlet;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.ApiException;
import com.campusconnect.util.Db;
import com.campusconnect.util.Http;
import com.campusconnect.util.Json;
import com.campusconnect.util.PasswordUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Map;

/** POST /api/login  (email, password, role) -> starts a server-side session. */
@WebServlet("/api/login")
public class LoginServlet extends ApiServlet {

    // Used so a wrong e-mail takes as long to reject as a wrong password (no user enumeration by timing).
    private static final String DUMMY_HASH = PasswordUtil.hash("not-a-real-password");

    @Override
    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String email = Http.param(req, "email").toLowerCase();
        String password = req.getParameter("password");
        String role = Http.param(req, "role");

        if (email.isEmpty() || password == null || password.isEmpty() || role.isEmpty()) {
            throw new ApiException(400, "Please fill all fields.");
        }

        Map<String, Object> row = Db.queryOne(
                "SELECT user_id, name, email, password, role FROM Users WHERE email = ?", email);

        String storedHash = row == null ? DUMMY_HASH : (String) row.get("password");
        boolean passwordOk = PasswordUtil.verify(password, storedHash);
        if (row == null || !passwordOk || !role.equals(row.get("role"))) {
            throw new ApiException(401, "Invalid email, password or role.");
        }

        // New session on login prevents session fixation.
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        SessionUser user = new SessionUser(((Number) row.get("user_id")).intValue(),
                (String) row.get("name"), (String) row.get("email"), (String) row.get("role"));
        req.getSession(true).setAttribute("user", user);

        Http.json(resp, 200, Json.obj("ok", true, "user", user.toMap(), "redirect", user.dashboard()));
    }
}
