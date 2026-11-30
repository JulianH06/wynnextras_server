package com.julianh06.wynnextras_server.webuilder;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class WynnBuilderVersionListParser {
    private static final String ARRAY_NAME = "wynn_version_names";
    private static final Pattern VERSION_PATTERN = Pattern.compile("^[0-9]+(?:\\.[0-9]+){3}$");
    private static final int MAX_VERSIONS = 1024;

    public List<String> parse(String javascript) throws CompatibilityValidationException {
        if (javascript == null) {
            throw new CompatibilityValidationException("Version-list response is empty");
        }

        int cursor = findArrayStart(javascript);
        if (cursor < 0) {
            throw new CompatibilityValidationException("Missing " + ARRAY_NAME + " array");
        }

        List<String> versions = new ArrayList<>();
        cursor++;
        while (true) {
            cursor = skipWhitespace(javascript, cursor);
            if (cursor >= javascript.length()) {
                throw new CompatibilityValidationException("Unterminated " + ARRAY_NAME + " array");
            }
            char current = javascript.charAt(cursor);
            if (current == ']') {
                break;
            }
            if (current != '\'' && current != '"') {
                throw new CompatibilityValidationException("Only quoted version strings are allowed in " + ARRAY_NAME);
            }

            ParsedString parsed = parseString(javascript, cursor);
            versions.add(parsed.value());
            if (versions.size() > MAX_VERSIONS) {
                throw new CompatibilityValidationException("Version list exceeds the 1024-entry link-format limit");
            }
            cursor = skipWhitespace(javascript, parsed.nextIndex());
            if (cursor >= javascript.length()) {
                throw new CompatibilityValidationException("Unterminated " + ARRAY_NAME + " array");
            }
            if (javascript.charAt(cursor) == ',') {
                cursor++;
            } else if (javascript.charAt(cursor) == ']') {
            } else {
                throw new CompatibilityValidationException("Expected comma or closing bracket in " + ARRAY_NAME);
            }
        }

        validateVersions(versions);
        return List.copyOf(versions);
    }

    public void validateVersions(List<String> versions) throws CompatibilityValidationException {
        if (versions == null || versions.isEmpty()) {
            throw new CompatibilityValidationException("Version list must not be empty");
        }
        if (versions.size() > MAX_VERSIONS) {
            throw new CompatibilityValidationException("Version list exceeds the 1024-entry link-format limit");
        }

        Set<String> unique = new HashSet<>();
        for (String version : versions) {
            if (version == null || version.length() > 64 || !VERSION_PATTERN.matcher(version).matches()) {
                throw new CompatibilityValidationException("Invalid WynnBuilder version: " + version);
            }
            if (!unique.add(version)) {
                throw new CompatibilityValidationException("Duplicate WynnBuilder version: " + version);
            }
        }
    }

    private static int findArrayStart(String input) throws CompatibilityValidationException {
        int cursor = 0;
        while (cursor < input.length()) {
            char current = input.charAt(cursor);
            if (current == '\'' || current == '"' || current == '`') {
                cursor = skipJavaScriptString(input, cursor, current);
                continue;
            }
            if (current == '/' && cursor + 1 < input.length()) {
                char next = input.charAt(cursor + 1);
                if (next == '/') {
                    cursor += 2;
                    while (cursor < input.length() && input.charAt(cursor) != '\n') {
                        cursor++;
                    }
                    continue;
                }
                if (next == '*') {
                    int end = input.indexOf("*/", cursor + 2);
                    if (end < 0) {
                        throw new CompatibilityValidationException("Unterminated JavaScript comment");
                    }
                    cursor = end + 2;
                    continue;
                }
            }
            if (Character.isJavaIdentifierStart(current)) {
                int start = cursor++;
                while (cursor < input.length() && Character.isJavaIdentifierPart(input.charAt(cursor))) {
                    cursor++;
                }
                if (input.regionMatches(start, ARRAY_NAME, 0, ARRAY_NAME.length())
                        && cursor - start == ARRAY_NAME.length()) {
                    int assignment = skipWhitespace(input, cursor);
                    if (assignment < input.length() && input.charAt(assignment) == '=') {
                        int array = skipWhitespace(input, assignment + 1);
                        if (array < input.length() && input.charAt(array) == '[') {
                            return array;
                        }
                    }
                }
                continue;
            }
            cursor++;
        }
        return -1;
    }

    private static int skipJavaScriptString(String input, int start, char quote)
            throws CompatibilityValidationException {
        for (int cursor = start + 1; cursor < input.length(); cursor++) {
            char current = input.charAt(cursor);
            if (current == '\\') {
                cursor++;
            } else if (current == quote) {
                return cursor + 1;
            }
        }
        throw new CompatibilityValidationException("Unterminated JavaScript string before " + ARRAY_NAME);
    }

    private static ParsedString parseString(String input, int start) throws CompatibilityValidationException {
        char quote = input.charAt(start);
        StringBuilder value = new StringBuilder();
        for (int index = start + 1; index < input.length(); index++) {
            char current = input.charAt(index);
            if (current == quote) {
                return new ParsedString(value.toString(), index + 1);
            }
            if (current == '\\' || current == '\n' || current == '\r') {
                throw new CompatibilityValidationException("Escapes and line breaks are not allowed inside version strings");
            }
            value.append(current);
        }
        throw new CompatibilityValidationException("Unterminated version string");
    }

    private static int skipWhitespace(String input, int cursor) {
        while (cursor < input.length() && Character.isWhitespace(input.charAt(cursor))) {
            cursor++;
        }
        return cursor;
    }

    private record ParsedString(String value, int nextIndex) {}
}
