package com.learnsphere.service;

import com.learnsphere.model.Course;
import com.learnsphere.repository.CourseRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;

/** Search, filtering and statistics over the course catalogue. */
public class CourseService {

    public static final String ALL = "All";

    private final CourseRepository repository;

    public CourseService(CourseRepository repository) {
        this.repository = repository;
    }

    /**
     * Returns courses matching every given filter, most popular first.
     * A null, blank or "All" filter matches everything.
     */
    public List<Course> search(String query, String category, String level) {
        return repository.findAll().stream()
                .filter(c -> matchesQuery(c, query))
                .filter(c -> matchesExactly(c.category(), category))
                .filter(c -> matchesExactly(c.level(), level))
                .sorted(Comparator.comparingInt(Course::learners).reversed())
                .toList();
    }

    public Optional<Course> findById(String id) {
        return repository.findById(id);
    }

    /** Category names, alphabetically. */
    public List<String> categories() {
        TreeSet<String> names = new TreeSet<>();
        repository.findAll().forEach(c -> names.add(c.category()));
        return List.copyOf(names);
    }

    public CatalogStats stats() {
        List<Course> all = repository.findAll();
        long learners = all.stream().mapToLong(Course::learners).sum();
        long instructors = all.stream().map(Course::instructor).distinct().count();
        double avgRating = all.stream().mapToDouble(Course::rating).average().orElse(0);
        long freeCourses = all.stream().filter(Course::isFree).count();
        return new CatalogStats(all.size(), learners, instructors, Math.round(avgRating * 10) / 10.0, freeCourses);
    }

    private static boolean matchesQuery(Course course, String query) {
        if (isBlank(query)) {
            return true;
        }
        String q = query.trim().toLowerCase(Locale.ROOT);
        return course.title().toLowerCase(Locale.ROOT).contains(q)
                || course.instructor().toLowerCase(Locale.ROOT).contains(q)
                || course.summary().toLowerCase(Locale.ROOT).contains(q);
    }

    private static boolean matchesExactly(String value, String filter) {
        return isBlank(filter) || ALL.equalsIgnoreCase(filter) || value.equalsIgnoreCase(filter.trim());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Headline numbers for the home page. */
    public record CatalogStats(int courses, long learners, long instructors, double averageRating,
                               long freeCourses) {
    }
}
