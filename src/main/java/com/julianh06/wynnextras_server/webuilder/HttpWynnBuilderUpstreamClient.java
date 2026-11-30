package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class HttpWynnBuilderUpstreamClient implements WynnBuilderUpstreamClient {
    private final CompatibilityProperties properties;
    private final ObjectMapper objectMapper;
    private final WynnBuilderResourceValidator resourceValidator;
    private final HttpClient httpClient;

    public HttpWynnBuilderUpstreamClient(
            CompatibilityProperties properties,
            ObjectMapper objectMapper,
            WynnBuilderResourceValidator resourceValidator) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.resourceValidator = resourceValidator;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(positiveDuration(properties.getConnectTimeout(), Duration.ofSeconds(5)))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public VersionListResponse fetchVersionList(String etag, String lastModified) throws Exception {
        HttpRequest.Builder request = baseRequest(properties.getVersionListSource())
                .header("Accept", "application/javascript, text/javascript, */*;q=0.1");
        if (isSafeHeaderValue(etag)) {
            request.header("If-None-Match", etag);
        }
        if (isSafeHeaderValue(lastModified)) {
            request.header("If-Modified-Since", lastModified);
        }

        HttpResponse<byte[]> response = sendLimited(request.GET().build(), properties.getMaxVersionListBytes());
        if (response.statusCode() == 304) {
            return VersionListResponse.notModified(
                    response.headers().firstValue("ETag").orElse(etag),
                    response.headers().firstValue("Last-Modified").orElse(lastModified));
        }
        requireSuccessful(response, properties.getVersionListSource());
        return VersionListResponse.content(
                new String(response.body(), StandardCharsets.UTF_8),
                response.headers().firstValue("ETag").orElse(null),
                response.headers().firstValue("Last-Modified").orElse(null));
    }

    @Override
    public void validateVersion(String version) throws Exception {
        for (CompatibilityManifest.ResourceDefinition resource
                : CompatibilityManifest.Resources.defaults().definitions()) {
            URI uri = resourceUri(version, resource.path());
            HttpRequest request = baseRequest(uri)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = sendLimited(request, properties.getMaxResourceBytes());
            requireSuccessful(response, uri);
            requireJsonContentType(response, uri);
            byte[] body = response.body();
            if (body.length == 0) {
                throw new CompatibilityValidationException(resource.name() + " is empty for version " + version);
            }

            JsonNode root;
            try {
                root = objectMapper.reader()
                        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readTree(body);
            } catch (JsonProcessingException e) {
                throw new CompatibilityValidationException(resource.name()
                        + " is not valid JSON for version " + version, e);
            }
            resourceValidator.validate(resource.name(), root);
        }
    }

    private HttpRequest.Builder baseRequest(URI uri) {
        return HttpRequest.newBuilder(uri)
                .timeout(positiveDuration(properties.getRequestTimeout(), Duration.ofSeconds(30)))
                .header("User-Agent", "WynnExtras-Server-WEBuilder-Compatibility/1")
                .header("Accept-Encoding", "identity");
    }

    private URI resourceUri(String version, String resourcePath) {
        String base = properties.getDataBaseUrl().toString();
        if (!base.endsWith("/")) {
            base += "/";
        }
        return URI.create(base).resolve(version + "/" + resourcePath);
    }

    private HttpResponse<byte[]> sendLimited(HttpRequest request, int limit)
            throws IOException, InterruptedException {
        if (limit <= 0) {
            throw new IOException("Configured body-size limit must be positive");
        }

        Duration timeout = positiveDuration(properties.getRequestTimeout(), Duration.ofSeconds(30));
        CompletableFuture<HttpResponse<byte[]>> responseFuture = httpClient.sendAsync(
                request,
                responseInfo -> new LimitedBodySubscriber(responseInfo, limit));
        try {
            return responseFuture.get(Math.max(1, timeout.toMillis()), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            responseFuture.cancel(true);
            throw new HttpTimeoutException("Timed out while reading the complete upstream response body");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException ioException) {
                throw ioException;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IOException("Failed to read upstream response", cause);
        } catch (InterruptedException e) {
            responseFuture.cancel(true);
            throw e;
        }
    }

    private static void requireSuccessful(HttpResponse<?> response, URI uri)
            throws CompatibilityValidationException {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new CompatibilityValidationException("Upstream returned HTTP "
                    + response.statusCode() + " for " + uri);
        }
    }

    private static void requireJsonContentType(HttpResponse<?> response, URI uri)
            throws CompatibilityValidationException {
        String contentType = response.headers().firstValue("Content-Type").orElse("")
                .toLowerCase(Locale.ROOT);
        if (!contentType.contains("application/json") && !contentType.contains("+json")) {
            throw new CompatibilityValidationException("Upstream returned non-JSON Content-Type for " + uri);
        }
    }

    private static boolean isSafeHeaderValue(String value) {
        return value != null && !value.isBlank() && value.length() <= 1024
                && value.indexOf('\r') < 0 && value.indexOf('\n') < 0;
    }

    private static Duration positiveDuration(Duration configured, Duration fallback) {
        return configured == null || configured.isZero() || configured.isNegative() ? fallback : configured;
    }

    private static final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final ByteArrayOutputStream output;
        private final int limit;
        private final IOException initialFailure;
        private Flow.Subscription subscription;
        private int total;

        private LimitedBodySubscriber(HttpResponse.ResponseInfo responseInfo, int limit) {
            this.limit = limit;
            long declaredLength = responseInfo.headers().firstValueAsLong("Content-Length").orElse(-1);
            this.initialFailure = declaredLength > limit
                    ? new IOException("Upstream response exceeds configured body-size limit")
                    : null;
            int initialSize = declaredLength >= 0
                    ? (int) Math.min(declaredLength, limit)
                    : Math.min(limit, 8192);
            this.output = new ByteArrayOutputStream(initialSize);
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            if (this.subscription != null) {
                subscription.cancel();
                return;
            }
            this.subscription = subscription;
            if (initialFailure != null) {
                subscription.cancel();
                body.completeExceptionally(initialFailure);
                return;
            }
            subscription.request(1);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (body.isDone()) {
                return;
            }
            try {
                for (ByteBuffer buffer : buffers) {
                    int remaining = buffer.remaining();
                    if (remaining > limit - total) {
                        throw new IOException("Upstream response exceeds configured body-size limit");
                    }
                    byte[] chunk = new byte[remaining];
                    buffer.get(chunk);
                    output.write(chunk, 0, chunk.length);
                    total += remaining;
                }
                subscription.request(1);
            } catch (IOException e) {
                subscription.cancel();
                body.completeExceptionally(e);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            body.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            body.complete(output.toByteArray());
        }
    }
}
