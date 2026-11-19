package com.julianh06.wynnextras_server.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ProfileTitleService {
    private static final Logger logger = LoggerFactory.getLogger(ProfileTitleService.class);
    private static final String DEFAULT_TITLES_RESOURCE = "profile_titles.txt";

    private final Path titlesFile;
    private volatile Map<String, String> profileTitles = Map.of();

    public ProfileTitleService(@Value("${profile-titles.file:config/profile_titles.txt}") String titlesFile) {
        this.titlesFile = Path.of(titlesFile).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void initialize() throws IOException {
        createExternalFileIfMissing();
        reload();
    }

    public synchronized int reload() throws IOException {
        Map<String, String> loadedTitles;

        if (Files.isRegularFile(titlesFile)) {
            try (BufferedReader reader = Files.newBufferedReader(titlesFile, StandardCharsets.UTF_8)) {
                loadedTitles = parse(reader, titlesFile.toString());
            }
        } else {
            ClassPathResource resource = new ClassPathResource(DEFAULT_TITLES_RESOURCE);
            if (!resource.exists()) {
                throw new IOException("Profile titles file not found: " + titlesFile);
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                loadedTitles = parse(reader, "classpath:" + DEFAULT_TITLES_RESOURCE);
            }
        }

        profileTitles = Map.copyOf(loadedTitles);
        logger.info("Loaded {} profile titles from {}", profileTitles.size(), getSource());
        return profileTitles.size();
    }

    public Map<String, String> getProfileTitles() {
        return profileTitles;
    }

    public String getSource() {
        return Files.isRegularFile(titlesFile)
                ? titlesFile.toString()
                : "classpath:" + DEFAULT_TITLES_RESOURCE;
    }

    private void createExternalFileIfMissing() {
        if (Files.exists(titlesFile)) {
            return;
        }

        ClassPathResource resource = new ClassPathResource(DEFAULT_TITLES_RESOURCE);
        if (!resource.exists()) {
            return;
        }

        try {
            Path parent = titlesFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (InputStream input = resource.getInputStream()) {
                Files.copy(input, titlesFile);
            }
            logger.info("Created editable profile titles file at {}", titlesFile);
        } catch (IOException e) {
            logger.warn("Could not create editable profile titles file at {}; using bundled fallback", titlesFile, e);
        }
    }

    private Map<String, String> parse(BufferedReader reader, String source) throws IOException {
        Map<String, String> titles = new LinkedHashMap<>();
        String line;
        int lineNumber = 0;

        while ((line = reader.readLine()) != null) {
            lineNumber++;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            int separator = line.indexOf('=');
            if (separator < 1) {
                throw new IOException("Invalid profile title at " + source + ":" + lineNumber
                        + " (expected username=title)");
            }

            String username = line.substring(0, separator).trim();
            String title = line.substring(separator + 1).trim();
            if (username.isEmpty() || title.isEmpty()) {
                throw new IOException("Blank username or title at " + source + ":" + lineNumber);
            }
            if (!username.matches("[A-Za-z0-9_]{1,16}")) {
                throw new IOException("Invalid Minecraft username at " + source + ":" + lineNumber);
            }
            if (titles.put(username, title) != null) {
                throw new IOException("Duplicate profile title for '" + username + "' at "
                        + source + ":" + lineNumber);
            }
        }

        return titles;
    }
}
