package com.julianh06.wynnextras_server.webuilder;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompatibilityServiceTest {
    private final CompatibilityProperties properties = new CompatibilityProperties();
    private final WynnBuilderVersionListParser parser = new WynnBuilderVersionListParser();
    private final CompatibilityManifestFactory factory = new CompatibilityManifestFactory(properties);
    private final CompatibilityManifestValidator validator =
            new CompatibilityManifestValidator(properties, factory, parser);
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-04T05:06:07Z"), ZoneOffset.UTC);

    @Test
    void successfulRefreshPublishesAndPersistsOnceWhileIdenticalRefreshIsStable() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        List<String> candidate = appendedVersion("2.2.7.0");
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any())).thenReturn(response(candidate));
        CompatibilityService service = service(store, upstream);

        CompatibilityManifest bootstrap = service.currentManifest();
        service.refresh();
        CompatibilityManifest published = service.currentManifest();

        ArgumentCaptor<CompatibilityManifest> saved = ArgumentCaptor.forClass(CompatibilityManifest.class);
        verify(store, times(1)).save(saved.capture());
        assertEquals(published, saved.getValue());
        assertNotEquals(bootstrap.revision(), published.revision());
        assertEquals(clock.instant(), published.publishedAt());
        verify(upstream, times(1)).validateVersion("2.2.7.0");

        service.refresh();
        assertEquals(published, service.currentManifest());
        verify(store, times(1)).save(any());
        verify(upstream, times(1)).validateVersion("2.2.7.0");
        service.shutdown();
    }

    @Test
    void partiallyPublishedVersionLeavesLastKnownGoodUntouched() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any())).thenReturn(response(appendedVersion("2.2.7.0")));
        org.mockito.Mockito.doThrow(new CompatibilityValidationException("recipes returned HTTP 404"))
                .when(upstream).validateVersion("2.2.7.0");
        CompatibilityService service = service(store, upstream);
        CompatibilityManifest bootstrap = service.currentManifest();

        service.refresh();

        assertEquals(bootstrap, service.currentManifest());
        verify(store, never()).save(any());
        service.shutdown();
    }

    @Test
    void unchangedBootstrapValidatesLatestAndPersistsOnlyOnce() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any()))
                .thenReturn(response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS));
        CompatibilityService service = service(store, upstream);

        service.refresh();
        service.refresh();

        verify(upstream, times(1)).validateVersion("2.2.6.0");
        verify(store, times(1)).save(service.currentManifest());
        service.shutdown();
    }

    @Test
    void upstreamFailureDoesNotAffectBootstrapAvailability() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any())).thenThrow(new java.io.IOException("offline"));
        CompatibilityService service = service(store, upstream);

        service.refresh();

        assertEquals(1, service.currentManifest().schemaVersion());
        assertEquals(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS.size(),
                service.currentManifest().wynnBuilder().versions().size());
        verify(store, never()).save(any());
        service.shutdown();
    }

    @Test
    void timeoutReleasesOverlapGuardForNextRefresh() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any()))
                .thenThrow(new HttpTimeoutException("body timed out"))
                .thenReturn(response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS));
        CompatibilityService service = service(store, upstream);

        service.refresh();
        service.refresh();

        verify(upstream, times(2)).fetchVersionList(any(), any());
        verify(upstream, times(1)).validateVersion("2.2.6.0");
        service.shutdown();
    }

    @Test
    void unexpectedFailureReleasesOverlapGuardForNextRefresh() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any()))
                .thenThrow(new IllegalStateException("unexpected failure"))
                .thenReturn(response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS));
        CompatibilityService service = service(store, upstream);

        service.refresh();
        service.refresh();

        verify(upstream, times(2)).fetchVersionList(any(), any());
        verify(upstream, times(1)).validateVersion("2.2.6.0");
        service.shutdown();
    }

    @Test
    void rejectedTaskSubmissionReleasesOverlapGuard() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        WynnBuilderUpstreamClient upstream = mock(WynnBuilderUpstreamClient.class);
        when(upstream.fetchVersionList(any(), any()))
                .thenReturn(response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS));
        CompatibilityService service = service(store, upstream);
        service.shutdown();

        service.scheduledRefresh();
        service.refresh();

        verify(upstream, times(1)).fetchVersionList(any(), any());
    }

    @Test
    void longRefreshDoesNotBlockOtherJobsOnSharedSchedulerThread() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        CountDownLatch refreshStarted = new CountDownLatch(1);
        CountDownLatch releaseRefresh = new CountDownLatch(1);
        CountDownLatch refreshFinished = new CountDownLatch(1);
        WynnBuilderUpstreamClient upstream = new WynnBuilderUpstreamClient() {
            @Override
            public VersionListResponse fetchVersionList(String etag, String lastModified) throws Exception {
                refreshStarted.countDown();
                try {
                    if (!releaseRefresh.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("test timed out");
                    }
                    return response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS);
                } finally {
                    refreshFinished.countDown();
                }
            }

            @Override
            public void validateVersion(String version) {
            }
        };
        CompatibilityService service = service(store, upstream);
        ExecutorService sharedScheduler = Executors.newSingleThreadExecutor();
        try {
            sharedScheduler.submit(service::scheduledRefresh).get(1, TimeUnit.SECONDS);
            assertTrue(refreshStarted.await(1, TimeUnit.SECONDS));

            Future<String> unrelatedScheduledJob = sharedScheduler.submit(() -> "completed");
            assertEquals("completed", unrelatedScheduledJob.get(1, TimeUnit.SECONDS));
            assertEquals(1, releaseRefresh.getCount());
        } finally {
            releaseRefresh.countDown();
            assertTrue(refreshFinished.await(5, TimeUnit.SECONDS));
            sharedScheduler.shutdownNow();
            service.shutdown();
        }
    }

    @Test
    void concurrentRefreshesPerformOnlyOneUpstreamRequest() throws Exception {
        CompatibilityManifestStore store = mock(CompatibilityManifestStore.class);
        when(store.load()).thenReturn(Optional.empty());
        CountDownLatch requestStarted = new CountDownLatch(1);
        CountDownLatch releaseRequest = new CountDownLatch(1);
        AtomicInteger fetches = new AtomicInteger();
        WynnBuilderUpstreamClient upstream = new WynnBuilderUpstreamClient() {
            @Override
            public VersionListResponse fetchVersionList(String etag, String lastModified) throws Exception {
                fetches.incrementAndGet();
                requestStarted.countDown();
                if (!releaseRequest.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("test timed out");
                }
                return response(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS);
            }

            @Override
            public void validateVersion(String version) {
            }
        };
        CompatibilityService service = service(store, upstream);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            executor.submit(service::scheduledRefresh);
            assertTrue(requestStarted.await(5, TimeUnit.SECONDS));
            executor.submit(service::scheduledRefresh).get(5, TimeUnit.SECONDS);
            releaseRequest.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
            assertEquals(1, fetches.get());
        } finally {
            releaseRequest.countDown();
            executor.shutdownNow();
            service.shutdown();
        }
    }

    private CompatibilityService service(
            CompatibilityManifestStore store,
            WynnBuilderUpstreamClient upstream) {
        return new CompatibilityService(factory, validator, store, parser, upstream, clock);
    }

    private static List<String> appendedVersion(String version) {
        List<String> versions = new ArrayList<>(CompatibilityManifestFactory.BOOTSTRAP_VERSIONS);
        versions.add(version);
        return versions;
    }

    private static WynnBuilderUpstreamClient.VersionListResponse response(List<String> versions) {
        String body = "const wynn_version_names = [" + versions.stream()
                .map(version -> "'" + version + "'")
                .reduce((left, right) -> left + "," + right)
                .orElseThrow() + "];";
        return WynnBuilderUpstreamClient.VersionListResponse.content(body, "\"upstream\"", "Wed, 01 Jan 2026 00:00:00 GMT");
    }
}
