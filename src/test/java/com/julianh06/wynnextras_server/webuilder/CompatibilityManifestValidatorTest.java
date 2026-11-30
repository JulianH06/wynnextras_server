package com.julianh06.wynnextras_server.webuilder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CompatibilityManifestValidatorTest {
    private final CompatibilityProperties properties = new CompatibilityProperties();
    private final WynnBuilderVersionListParser parser = new WynnBuilderVersionListParser();
    private final CompatibilityManifestFactory factory = new CompatibilityManifestFactory(properties);
    private final CompatibilityManifestValidator validator =
            new CompatibilityManifestValidator(properties, factory, parser);

    @Test
    void appendOnlyValidationAcceptsOnlyTrueExtensions() {
        List<String> published = new ArrayList<>(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS);
        published.add("2.2.7.0");
        List<String> extension = new ArrayList<>(published);
        extension.add("2.2.7.1");

        assertDoesNotThrow(() -> validator.validateCandidate(extension, published));
        assertDoesNotThrow(() -> validator.validateCandidate(published, published));

        assertThrows(CompatibilityValidationException.class,
                () -> validator.validateCandidate(published.subList(0, published.size() - 1), published));

        List<String> renamed = new ArrayList<>(extension);
        renamed.set(published.size() - 1, "2.2.7.9");
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validateCandidate(renamed, published));

        List<String> reordered = new ArrayList<>(extension);
        String previous = reordered.set(published.size() - 1, reordered.get(published.size()));
        reordered.set(published.size(), previous);
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validateCandidate(reordered, published));
    }
}
