package com.learnsphere.service;

import com.learnsphere.model.Course;
import com.learnsphere.repository.CourseRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CourseServiceTest {

    private static Course course(String id, String category, String level, int learners, int price) {
        return new Course(id, "Title " + id, "Teacher " + id, category, level, 3, 4.0 + learners / 1000.0,
                learners, price, "📘", "About " + id, List.of("Intro"));
    }

    private final CourseService service = new CourseService(new CourseRepository(List.of(
            course("a", "DevOps", "Beginner", 100, 0),
            course("b", "Cloud", "Advanced", 300, 500),
            course("c", "DevOps", "Advanced", 200, 900))));

    @Test
    void searchWithoutFiltersReturnsAllMostPopularFirst() {
        List<String> ids = service.search(null, null, null).stream().map(Course::id).toList();
        assertEquals(List.of("b", "c", "a"), ids);
    }

    @Test
    void allAndBlankFiltersMatchEverything() {
        assertEquals(3, service.search("  ", "All", "").size());
    }

    @Test
    void filtersByCategoryAndLevelIgnoringCase() {
        List<Course> result = service.search(null, "devops", "ADVANCED");
        assertEquals(1, result.size());
        assertEquals("c", result.getFirst().id());
    }

    @Test
    void queryMatchesTitleInstructorOrSummary() {
        assertEquals("a", service.search("title a", null, null).getFirst().id());
        assertEquals("b", service.search("TEACHER B", null, null).getFirst().id());
        assertEquals("c", service.search("about c", null, null).getFirst().id());
        assertTrue(service.search("kubernetes", null, null).isEmpty());
    }

    @Test
    void findsCourseById() {
        assertTrue(service.findById("b").isPresent());
        assertFalse(service.findById("zzz").isPresent());
    }

    @Test
    void categoriesAreDistinctAndSorted() {
        assertEquals(List.of("Cloud", "DevOps"), service.categories());
    }

    @Test
    void statsSummariseTheCatalogue() {
        CourseService.CatalogStats stats = service.stats();
        assertEquals(3, stats.courses());
        assertEquals(600, stats.learners());
        assertEquals(3, stats.instructors());
        assertEquals(4.2, stats.averageRating());
        assertEquals(1, stats.freeCourses());
    }

    @Test
    void statsOfEmptyCatalogueAreZero() {
        CourseService.CatalogStats stats = new CourseService(new CourseRepository(List.of())).stats();
        assertEquals(0, stats.courses());
        assertEquals(0.0, stats.averageRating());
    }

    @Test
    void defaultCatalogueIsNotEmpty() {
        CourseService real = new CourseService(new CourseRepository());
        assertTrue(real.stats().courses() >= 10);
        assertTrue(real.findById("git-mastery").isPresent());
    }
}
