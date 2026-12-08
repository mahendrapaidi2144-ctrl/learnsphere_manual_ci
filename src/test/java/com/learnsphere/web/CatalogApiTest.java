package com.learnsphere.web;

import com.learnsphere.repository.CourseRepository;
import com.learnsphere.service.CourseService;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogApiTest {

    private final CatalogApi api = new CatalogApi(new CourseService(new CourseRepository()),
            new AppInfo("LearnSphere", "1.0.7", "7", "abc1234"));

    @Test
    void listsCourses() {
        ApiResponse r = api.courses(null, null, null, null);
        assertEquals(200, r.status());
        assertTrue(r.body().startsWith("[{"));
        assertTrue(r.body().contains("\"id\":\"docker-zero-to-hero\""));
    }

    @Test
    void filtersCourses() {
        ApiResponse r = api.courses("/", null, "Security", null);
        assertTrue(r.body().contains("devsecops-trivy"));
        assertTrue(!r.body().contains("git-mastery"));
    }

    @Test
    void returnsOneCourse() {
        ApiResponse r = api.courses("/git-mastery", null, null, null);
        assertEquals(200, r.status());
        assertTrue(r.body().startsWith("{\"id\":\"git-mastery\""));
        assertTrue(r.body().contains("\"lessons\":["));
    }

    @Test
    void unknownCourseIs404() {
        ApiResponse r = api.courses("/nope", null, null, null);
        assertEquals(404, r.status());
        assertTrue(r.body().contains("Course not found: nope"));
    }

    @Test
    void statsIncludeCategories() {
        ApiResponse r = api.stats();
        assertTrue(r.body().contains("\"courses\":10"));
        assertTrue(r.body().contains("\"categories\":[\"Cloud\",\"DevOps\""));
    }

    @Test
    void healthReportsBuildInfo() {
        String body = api.health().body();
        assertTrue(body.startsWith("{\"status\":\"UP\""));
        assertTrue(body.contains("\"version\":\"1.0.7\""));
        assertTrue(body.contains("\"build\":\"7\""));
        assertTrue(body.contains("\"commit\":\"abc1234\""));
    }

    @Test
    void idFromPathHandlesSlashes() {
        assertNull(CatalogApi.idFromPath(null));
        assertNull(CatalogApi.idFromPath("/"));
        assertEquals("abc", CatalogApi.idFromPath("/abc/"));
    }

    @Test
    void appInfoReadsPropertiesWithDefaults() throws IOException {
        String props = "app.name=X\napp.version=2.0.1\n";
        AppInfo info = AppInfo.from(new ByteArrayInputStream(props.getBytes(StandardCharsets.UTF_8)));
        assertEquals("X", info.name());
        assertEquals("2.0.1", info.version());
        assertEquals("local", info.buildNumber());
        assertEquals("dev", AppInfo.from(null).version());
    }

    @Test
    void appInfoLoadsFilteredFileFromClasspath() {
        AppInfo info = AppInfo.load();
        assertEquals("LearnSphere", info.name());
    }
}
