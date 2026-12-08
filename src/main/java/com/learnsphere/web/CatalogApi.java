package com.learnsphere.web;

import com.learnsphere.model.Course;
import com.learnsphere.service.CourseService;
import com.learnsphere.util.Json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The HTTP API without the servlet plumbing, so it can be unit-tested directly.
 * Servlets only translate requests into calls on this class.
 */
public class CatalogApi {

    private final CourseService service;
    private final AppInfo appInfo;

    public CatalogApi(CourseService service, AppInfo appInfo) {
        this.service = service;
        this.appInfo = appInfo;
    }

    /**
     * GET /api/courses?q=&amp;category=&amp;level=  lists courses.
     * GET /api/courses/{id}                    returns one course.
     */
    public ApiResponse courses(String pathInfo, String query, String category, String level) {
        String id = idFromPath(pathInfo);
        if (id == null) {
            List<Map<String, Object>> items = service.search(query, category, level).stream()
                    .map(CatalogApi::toMap)
                    .toList();
            return ApiResponse.ok(Json.write(items));
        }
        return service.findById(id)
                .map(c -> ApiResponse.ok(Json.write(toMap(c))))
                .orElseGet(() -> ApiResponse.notFound(Json.write(Map.of("error", "Course not found: " + id))));
    }

    /** GET /api/stats */
    public ApiResponse stats() {
        CourseService.CatalogStats s = service.stats();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("courses", s.courses());
        m.put("learners", s.learners());
        m.put("instructors", s.instructors());
        m.put("averageRating", s.averageRating());
        m.put("freeCourses", s.freeCourses());
        m.put("categories", service.categories());
        return ApiResponse.ok(Json.write(m));
    }

    /** GET /health */
    public ApiResponse health() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "UP");
        m.put("app", appInfo.name());
        m.put("version", appInfo.version());
        m.put("build", appInfo.buildNumber());
        m.put("commit", appInfo.gitCommit());
        m.put("java", System.getProperty("java.version"));
        return ApiResponse.ok(Json.write(m));
    }

    static String idFromPath(String pathInfo) {
        if (pathInfo == null) {
            return null;
        }
        int start = 0;
        int end = pathInfo.length();
        while (start < end && pathInfo.charAt(start) == '/') {
            start++;
        }
        while (end > start && pathInfo.charAt(end - 1) == '/') {
            end--;
        }
        return start == end ? null : pathInfo.substring(start, end);
    }

    static Map<String, Object> toMap(Course c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.id());
        m.put("title", c.title());
        m.put("instructor", c.instructor());
        m.put("category", c.category());
        m.put("level", c.level());
        m.put("durationHours", c.durationHours());
        m.put("rating", c.rating());
        m.put("learners", c.learners());
        m.put("priceInr", c.priceInr());
        m.put("free", c.isFree());
        m.put("icon", c.icon());
        m.put("summary", c.summary());
        m.put("lessons", c.lessons());
        return m;
    }
}
