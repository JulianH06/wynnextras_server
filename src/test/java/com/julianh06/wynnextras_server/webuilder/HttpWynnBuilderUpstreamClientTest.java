package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpWynnBuilderUpstreamClientTest {
    private static final Map<String, String> VALID_RESOURCES = Map.of(
            "items.json", "{\"items\":[{}]}",
            "aspects.json", "{\"aspect\":{}}",
            "atree.json", "{\"node\":{}}",
            "ingreds.json", "[{}]",
            "recipes.json", "{\"recipes\":[{}]}",
            "tomes.json", "{\"tomes\":[{}]}",
            "encoding_consts.json", """
                    {
                      "EQUIPMENT_KIND":{"NORMAL":0,"CRAFTED":1,"CUSTOM":2,"BITLEN":2},
                      "EQUIPMENT_NUM":9,
                      "ITEM_ID_BITLEN":13,
                      "POWDER_ELEMENTS":["E","T","W","F","A"],
                      "POWDER_TIERS":7,
                      "POWDER_WRAPPER_BITLEN":2,
                      "POWDER_ID_BITLEN":6,
                      "TOME_NUM":14,
                      "TOME_ID_BITLEN":8,
                      "NUM_ASPECTS":5,
                      "ASPECT_ID_BITLEN":5,
                      "ASPECT_TIER_BITLEN":2,
                      "SP_TYPES":5,
                      "MAX_SP_BITLEN":12,
                      "MAX_LEVEL":121,
                      "LEVEL_BITLEN":7
                    }
                    """);

    @Test
    void timesOutWhenResponseBodyStallsAfterHeaders() throws Exception {
        CountDownLatch bodyStarted = new CountDownLatch(1);
        CountDownLatch releaseBody = new CountDownLatch(1);
        HttpServer server = server(exchange -> {
            exchange.sendResponseHeaders(200, 64);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write('x');
                responseBody.flush();
                bodyStarted.countDown();
                try {
                    releaseBody.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        try {
            CompatibilityProperties properties = properties(server);
            properties.setRequestTimeout(Duration.ofMillis(200));
            HttpWynnBuilderUpstreamClient client = client(properties);

            assertTimeoutPreemptively(Duration.ofSeconds(2), () ->
                    assertThrows(HttpTimeoutException.class,
                            () -> client.fetchVersionList(null, null)));
            assertTrue(bodyStarted.await(1, TimeUnit.SECONDS));
        } finally {
            releaseBody.countDown();
            server.stop(0);
        }
    }

    @Test
    void acceptsWhitespaceAfterJsonRoot() throws Exception {
        HttpServer server = resourceServer("\n \t\r");
        try {
            HttpWynnBuilderUpstreamClient client = client(properties(server));
            assertDoesNotThrow(() -> client.validateVersion("test-version"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsGarbageAfterJsonRoot() throws Exception {
        HttpServer server = resourceServer(" trailing-garbage");
        try {
            HttpWynnBuilderUpstreamClient client = client(properties(server));
            assertThrows(CompatibilityValidationException.class,
                    () -> client.validateVersion("test-version"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsSecondJsonRootValue() throws Exception {
        HttpServer server = resourceServer(" {\"second\":true}");
        try {
            HttpWynnBuilderUpstreamClient client = client(properties(server));
            assertThrows(CompatibilityValidationException.class,
                    () -> client.validateVersion("test-version"));
        } finally {
            server.stop(0);
        }
    }

    private static HttpWynnBuilderUpstreamClient client(CompatibilityProperties properties) {
        return new HttpWynnBuilderUpstreamClient(
                properties,
                new ObjectMapper(),
                new WynnBuilderResourceValidator());
    }

    private static CompatibilityProperties properties(HttpServer server) {
        URI baseUri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        CompatibilityProperties properties = new CompatibilityProperties();
        properties.setVersionListSource(baseUri.resolve("/versions"));
        properties.setDataBaseUrl(baseUri.resolve("/data/"));
        properties.setConnectTimeout(Duration.ofSeconds(1));
        properties.setRequestTimeout(Duration.ofSeconds(2));
        return properties;
    }

    private static HttpServer resourceServer(String itemsSuffix) throws IOException {
        return server(exchange -> {
            String path = exchange.getRequestURI().getPath();
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            String resource = VALID_RESOURCES.get(fileName);
            if (resource == null) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            if (fileName.equals("items.json")) {
                resource += itemsSuffix;
            }
            byte[] body = resource.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(body);
            }
        });
    }

    private static HttpServer server(ThrowingHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                handler.handle(exchange);
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server;
    }

    @FunctionalInterface
    private interface ThrowingHandler {
        void handle(HttpExchange exchange) throws IOException;
    }
}
