package com.campusconnect.servlet;

import com.campusconnect.util.ApiException;
import com.campusconnect.util.Http;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Base class for the JSON API servlets. Subclasses override get() and/or post();
 * errors (ApiException, SQL problems) are turned into a JSON error response here, once.
 */
public abstract class ApiServlet extends HttpServlet {

    private static final Logger LOG = Logger.getLogger(ApiServlet.class.getName());

    protected void get(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw new ApiException(405, "Method not allowed.");
    }

    protected void post(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw new ApiException(405, "Method not allowed.");
    }

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            req.setCharacterEncoding("UTF-8");
            switch (req.getMethod()) {
                case "GET" -> get(req, resp);
                case "POST" -> post(req, resp);
                default -> throw new ApiException(405, "Method not allowed.");
            }
        } catch (ApiException e) {
            Http.error(resp, e.getStatus(), e.getMessage());
        } catch (IllegalStateException e) {
            // Thrown by the container when an upload is larger than @MultipartConfig allows.
            LOG.log(Level.WARNING, "Bad request", e);
            Http.error(resp, 400, "Request too large or invalid (files must be under 5 MB).");
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Request failed: " + req.getRequestURI(), e);
            Http.error(resp, 500, "Server error. Please try again.");
        }
    }
}
