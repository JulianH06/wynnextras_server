package com.julianh06.wynnextras_server.webuilder;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CompatibilityControllerTest {
    @Test
    void returnsSchemaCacheHeadersAndHonorsIfNoneMatch() throws Exception {
        CompatibilityProperties properties = new CompatibilityProperties();
        CompatibilityManifest manifest = new CompatibilityManifestFactory(properties).create(
                CompatibilityManifestFactory.BOOTSTRAP_VERSIONS,
                Instant.parse("2026-01-02T03:04:05Z"));
        CompatibilityService service = mock(CompatibilityService.class);
        when(service.currentManifest()).thenReturn(manifest);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new CompatibilityController(service)).build();

        mockMvc.perform(get("/api/webuilder/compatibility"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"))
                .andExpect(jsonPath("$.schemaVersion").value(1))
                .andExpect(jsonPath("$.revision").value(manifest.revision()))
                .andExpect(jsonPath("$.wynnBuilder.latestIndex").value(
                        CompatibilityManifestFactory.BOOTSTRAP_VERSIONS.size() - 1))
                .andExpect(header().string("ETag", '"' + manifest.revision() + '"'))
                .andExpect(header().string("Last-Modified", containsString("GMT")))
                .andExpect(header().string("Cache-Control", "public, max-age=300, stale-if-error=86400"));

        mockMvc.perform(get("/api/webuilder/compatibility")
                        .header("If-None-Match", '"' + manifest.revision() + '"'))
                .andExpect(status().isNotModified())
                .andExpect(content().string(""))
                .andExpect(header().string("ETag", '"' + manifest.revision() + '"'));
    }
}
