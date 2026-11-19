package com.julianh06.wynnextras_server.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileTitleServiceTest {
    @TempDir
    Path tempDir;

    @Test
    void reloadsTitlesFromExternalFile() throws IOException {
        Path titlesFile = tempDir.resolve("profile_titles.txt");
        Files.writeString(titlesFile, "PlayerOne=First title\n");
        ProfileTitleService service = new ProfileTitleService(titlesFile.toString());

        assertEquals(1, service.reload());
        assertEquals("First title", service.getProfileTitles().get("PlayerOne"));

        Files.writeString(titlesFile, "PlayerOne=Updated title\nPlayerTwo=Second title\n");

        assertEquals(2, service.reload());
        assertEquals("Updated title", service.getProfileTitles().get("PlayerOne"));
        assertEquals("Second title", service.getProfileTitles().get("PlayerTwo"));
    }

    @Test
    void keepsPreviousTitlesWhenReloadFileIsInvalid() throws IOException {
        Path titlesFile = tempDir.resolve("profile_titles.txt");
        Files.writeString(titlesFile, "PlayerOne=Working title\n");
        ProfileTitleService service = new ProfileTitleService(titlesFile.toString());
        service.reload();

        Files.writeString(titlesFile, "invalid line without separator\n");

        assertThrows(IOException.class, service::reload);
        assertEquals("Working title", service.getProfileTitles().get("PlayerOne"));
    }
}
