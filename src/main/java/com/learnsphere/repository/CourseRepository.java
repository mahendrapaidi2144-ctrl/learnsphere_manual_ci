package com.learnsphere.repository;

import com.learnsphere.model.Course;

import java.util.List;
import java.util.Optional;

/**
 * In-memory course catalogue. A real platform would read from a database;
 * keeping the data in code lets the pipeline focus on build, scan and deploy.
 */
public class CourseRepository {

    private final List<Course> courses;

    public CourseRepository() {
        this(defaultCourses());
    }

    public CourseRepository(List<Course> courses) {
        this.courses = List.copyOf(courses);
    }

    public List<Course> findAll() {
        return courses;
    }

    public Optional<Course> findById(String id) {
        return courses.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    private static List<Course> defaultCourses() {
        return List.of(
                new Course("linux-essentials", "Linux Essentials for Engineers", "Ananya Rao", "DevOps",
                        "Beginner", 8, 4.8, 12840, 0, "🐧",
                        "Get comfortable on the command line: files, permissions, processes, services and shell scripting.",
                        List.of("The shell and the filesystem", "Users, groups and permissions",
                                "Processes and systemd services", "Package management", "Your first Bash script")),
                new Course("git-mastery", "Git & GitHub Mastery", "Rahul Menon", "DevOps",
                        "Beginner", 6, 4.7, 9875, 499, "🌿",
                        "Branching, merging, rebasing and pull requests, the way real teams use them.",
                        List.of("Commits and history", "Branches and merges", "Rebasing safely",
                                "Remotes and pull requests", "Resolving conflicts")),
                new Course("maven-build", "Build Automation with Maven", "Sneha Iyer", "DevOps",
                        "Intermediate", 5, 4.6, 5320, 799, "🧱",
                        "Understand the Maven lifecycle, dependencies, plugins and publishing artifacts to Nexus.",
                        List.of("POM anatomy", "The build lifecycle", "Dependency scopes",
                                "Plugins and goals", "Publishing to a repository manager")),
                new Course("docker-zero-to-hero", "Docker: Zero to Hero", "Vikram Shah", "Cloud",
                        "Intermediate", 10, 4.9, 15210, 999, "🐳",
                        "Images, containers, networks and volumes. Package any app and run it anywhere.",
                        List.of("Containers vs virtual machines", "Writing a Dockerfile", "Networking modes",
                                "Volumes and persistence", "Multi-stage builds")),
                new Course("code-quality-sonar", "Code Quality with SonarQube", "Priya Nair", "Quality",
                        "Intermediate", 4, 4.5, 3480, 699, "🔍",
                        "Bugs, code smells, coverage and quality gates, and how to stop bad code before it ships.",
                        List.of("Static analysis basics", "Rules and quality profiles", "Measuring coverage",
                                "Designing a quality gate", "Fixing issues fast")),
                new Course("devsecops-trivy", "DevSecOps with Trivy", "Arjun Kapoor", "Security",
                        "Advanced", 5, 4.7, 2950, 1199, "🛡️",
                        "Scan code, dependencies and images for vulnerabilities and secrets, and fail builds on what matters.",
                        List.of("What a CVE is", "Filesystem and dependency scans", "Image scanning",
                                "Secret detection", "Severity gates in a pipeline")),
                new Course("azure-fundamentals", "Azure Fundamentals", "Meera Pillai", "Cloud",
                        "Beginner", 7, 4.6, 8740, 0, "☁️",
                        "Virtual machines, networking, NSGs and storage: the building blocks of Azure.",
                        List.of("Regions and resource groups", "Virtual machines", "VNets and NSGs",
                                "Storage accounts", "Cost management")),
                new Course("tomcat-admin", "Apache Tomcat Administration", "Karthik Reddy", "Cloud",
                        "Intermediate", 4, 4.4, 2110, 599, "🐱",
                        "Install, configure and secure Tomcat, and deploy WAR files the right way.",
                        List.of("Tomcat architecture", "Running as a systemd service", "Deploying WARs",
                                "The Manager app and its users", "Logs and troubleshooting")),
                new Course("cicd-jenkins-gha", "CI/CD with Jenkins & GitHub Actions", "Divya Joshi", "DevOps",
                        "Advanced", 9, 4.8, 7630, 1499, "🚀",
                        "Turn the commands you run by hand into a pipeline that runs on every commit.",
                        List.of("Why automate", "Pipelines as code", "Stages, agents and runners",
                                "Credentials and secrets", "From commit to production")),
                new Course("java-21", "Modern Java 21", "Nikhil Verma", "Programming",
                        "Intermediate", 12, 4.7, 11020, 899, "☕",
                        "Records, sealed types, pattern matching and virtual threads in modern Java.",
                        List.of("Records", "Sealed classes", "Pattern matching for switch",
                                "Virtual threads", "The new HTTP client")));
    }
}
