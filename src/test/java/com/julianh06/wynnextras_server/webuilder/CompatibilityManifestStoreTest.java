package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityManifestStoreTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void validStateSurvivesRestartAndCorruptStateIsIgnored() throws Exception {
        CompatibilityProperties properties = new CompatibilityProperties();
        properties.setStateFile(temporaryDirectory.resolve("state.json"));
        WynnBuilderVersionListParser parser = new WynnBuilderVersionListParser();
        CompatibilityManifestFactory factory = new CompatibilityManifestFactory(properties);
        CompatibilityManifestValidator validator =
                new CompatibilityManifestValidator(properties, factory, parser);
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        CompatibilityManifestStore store = new CompatibilityManifestStore(objectMapper, validator, properties);

        CompatibilityManifest expected = factory.create(
                CompatibilityManifestFactory.BOOTSTRAP_VERSIONS,
                Instant.parse("2026-01-02T03:04:05Z"));
        store.save(expected);
        assertEquals(expected, store.load().orElseThrow());

        Files.writeString(properties.getStateFile(), "{broken");
        assertTrue(store.load().isEmpty());
        assertEquals(factory.bootstrap(), store.load().orElseGet(factory::bootstrap));
    }
}
