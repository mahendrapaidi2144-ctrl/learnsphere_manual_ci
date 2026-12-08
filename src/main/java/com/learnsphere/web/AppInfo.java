package com.learnsphere.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Build information stamped in by Maven resource filtering (see app.properties).
 * It lets anyone check which version is running on Tomcat.
 */
public record AppInfo(String name, String version, String buildNumber, String gitCommit) {

    public static AppInfo load() {
        try (InputStream in = AppInfo.class.getResourceAsStream("/app.properties")) {
            return from(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read app.properties", e);
        }
    }

    static AppInfo from(InputStream in) throws IOException {
        Properties p = new Properties();
        if (in != null) {
            p.load(in);
        }
        return new AppInfo(
                p.getProperty("app.name", "LearnSphere"),
                p.getProperty("app.version", "dev"),
                p.getProperty("build.number", "local"),
                p.getProperty("git.commit", "unknown"));
    }
}
