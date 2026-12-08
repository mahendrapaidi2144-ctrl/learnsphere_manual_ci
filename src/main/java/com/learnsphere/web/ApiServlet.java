package com.learnsphere.web;

import com.learnsphere.repository.CourseRepository;
import com.learnsphere.service.CourseService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/** Thin adapter from HTTP to {@link CatalogApi}. */
@WebServlet(urlPatterns = {"/api/courses", "/api/courses/*", "/api/stats", "/health"})
public class ApiServlet extends HttpServlet {

    private final transient CatalogApi api =
            new CatalogApi(new CourseService(new CourseRepository()), AppInfo.load());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        ApiResponse result = switch (req.getServletPath()) {
            case "/api/stats" -> api.stats();
            case "/health" -> api.health();
            default -> api.courses(req.getPathInfo(), req.getParameter("q"),
                    req.getParameter("category"), req.getParameter("level"));
        };
        resp.setStatus(result.status());
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        try {
            resp.getWriter().write(result.body());
        } catch (IOException e) {
            // The client went away mid-response; nothing useful to send back.
            log("Could not write API response", e);
        }
    }
}
