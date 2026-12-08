package com.learnsphere.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the servlet with tiny JDK-proxy fakes, so no mocking library is needed. */
class ApiServletTest {

    private static final class FakeResponse {
        final StringWriter body = new StringWriter();
        final Map<String, Object> recorded = new HashMap<>();

        HttpServletResponse proxy() {
            return (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{HttpServletResponse.class}, (p, m, args) -> {
                        if (m.getName().equals("getWriter")) {
                            return new PrintWriter(body, true);
                        }
                        if (args != null && args.length > 0) {
                            recorded.put(m.getName(), args[args.length - 1]);
                        }
                        return null;
                    });
        }
    }

    private static HttpServletRequest request(String servletPath, String pathInfo, Map<String, String> params) {
        return (HttpServletRequest) Proxy.newProxyInstance(ApiServletTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (p, m, args) -> switch (m.getName()) {
                    case "getServletPath" -> servletPath;
                    case "getPathInfo" -> pathInfo;
                    case "getParameter" -> params.get((String) args[0]);
                    default -> null;
                });
    }

    private static FakeResponse call(String servletPath, String pathInfo, Map<String, String> params) {
        FakeResponse resp = new FakeResponse();
        new ApiServlet().doGet(request(servletPath, pathInfo, params), resp.proxy());
        return resp;
    }

    @Test
    void servesHealthAsJson() {
        FakeResponse r = call("/health", null, Map.of());
        assertEquals(200, r.recorded.get("setStatus"));
        assertEquals("application/json", r.recorded.get("setContentType"));
        assertEquals("no-store", r.recorded.get("setHeader"));
        assertTrue(r.body.toString().contains("\"status\":\"UP\""));
    }

    @Test
    void servesStats() {
        assertTrue(call("/api/stats", null, Map.of()).body.toString().contains("\"courses\":10"));
    }

    @Test
    void servesFilteredCourses() {
        String body = call("/api/courses", null, Map.of("level", "Advanced")).body.toString();
        assertTrue(body.contains("devsecops-trivy"));
        assertTrue(!body.contains("linux-essentials"));
    }

    @Test
    void servesOneCourseOr404() {
        assertTrue(call("/api/courses", "/java-21", Map.of()).body.toString().contains("Modern Java 21"));
        assertEquals(404, call("/api/courses", "/missing", Map.of()).recorded.get("setStatus"));
    }
}
