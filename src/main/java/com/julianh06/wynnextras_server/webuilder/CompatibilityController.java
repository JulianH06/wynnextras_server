package com.julianh06.wynnextras_server.webuilder;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;

@RestController
public class CompatibilityController {
    private static final String CACHE_CONTROL = "public, max-age=300, stale-if-error=86400";

    private final CompatibilityService compatibilityService;

    public CompatibilityController(CompatibilityService compatibilityService) {
        this.compatibilityService = compatibilityService;
    }

    @GetMapping(value = "/api/webuilder/compatibility", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CompatibilityManifest> compatibility(
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        CompatibilityManifest manifest = compatibilityService.currentManifest();
        HttpHeaders headers = responseHeaders(manifest);
        if (etagMatches(ifNoneMatch, manifest.revision())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).headers(headers).build();
        }
        return ResponseEntity.ok().headers(headers).body(manifest);
    }

    private static HttpHeaders responseHeaders(CompatibilityManifest manifest) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setETag('"' + manifest.revision() + '"');
        headers.setLastModified(manifest.publishedAt().toEpochMilli());
        headers.set(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL);
        return headers;
    }

    private static boolean etagMatches(String ifNoneMatch, String revision) {
        if (ifNoneMatch == null || ifNoneMatch.isBlank()) {
            return false;
        }
        return Arrays.stream(ifNoneMatch.split(","))
                .map(String::trim)
                .anyMatch(value -> value.equals("*") || stripWeakAndQuotes(value).equals(revision));
    }

    private static String stripWeakAndQuotes(String value) {
        if (value.startsWith("W/")) {
            value = value.substring(2).trim();
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }
}
