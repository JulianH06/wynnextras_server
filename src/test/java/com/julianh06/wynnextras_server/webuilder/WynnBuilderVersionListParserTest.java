package com.julianh06.wynnextras_server.webuilder;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WynnBuilderVersionListParserTest {
    private final WynnBuilderVersionListParser parser = new WynnBuilderVersionListParser();

    @Test
    void parsesRealStyleMultilineSingleQuotedArray() throws Exception {
        String javascript = """
                // wynn_version_names is declared below.
                const note = "wynn_version_names = ['not-the-array']";
                const unrelated = ['ignore-me'];
                const wynn_version_names = [
                    '2.0.1.1',
                    '2.0.1.2',
                    '2.0.2.1'
                ];
                const WYNN_VERSION_LATEST = wynn_version_names.length - 1;
                """;

        assertEquals(List.of("2.0.1.1", "2.0.1.2", "2.0.2.1"), parser.parse(javascript));
    }

    @Test
    void acceptsDoubleQuotesAndWhitespace() throws Exception {
        assertEquals(List.of("2.0.1.1"), parser.parse("let wynn_version_names = [ \n \"2.0.1.1\" \n ];"));
    }

    @Test
    void rejectsDuplicatesAndInvalidVersions() {
        assertThrows(CompatibilityValidationException.class,
                () -> parser.parse("const wynn_version_names = ['2.0.1.1', '2.0.1.1'];"));
        assertThrows(CompatibilityValidationException.class,
                () -> parser.parse("const wynn_version_names = ['2.0.1'];"));
    }

    @Test
    void rejectsMoreThan1024Entries() {
        String versions = IntStream.range(0, 1025)
                .mapToObj(index -> "'1.0.0." + index + "'")
                .reduce((left, right) -> left + "," + right)
                .orElseThrow();

        assertThrows(CompatibilityValidationException.class,
                () -> parser.parse("const wynn_version_names = [" + versions + "];"));
    }
}
