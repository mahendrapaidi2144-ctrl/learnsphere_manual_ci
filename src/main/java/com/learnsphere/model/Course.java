package com.learnsphere.model;

import java.util.List;

/**
 * A course in the LearnSphere catalogue.
 *
 * @param id             unique slug, used in URLs
 * @param title          course title
 * @param instructor     instructor name
 * @param category       catalogue category, e.g. "DevOps"
 * @param level          Beginner, Intermediate or Advanced
 * @param durationHours  total video hours
 * @param rating         average rating out of 5
 * @param learners       number of enrolled learners
 * @param priceInr       price in rupees, 0 means free
 * @param icon           emoji shown on the course card
 * @param summary        one-paragraph description
 * @param lessons        lesson titles, in order
 */
public record Course(
        String id,
        String title,
        String instructor,
        String category,
        String level,
        int durationHours,
        double rating,
        int learners,
        int priceInr,
        String icon,
        String summary,
        List<String> lessons) {

    public Course {
        lessons = List.copyOf(lessons);
    }

    public boolean isFree() {
        return priceInr == 0;
    }
}
