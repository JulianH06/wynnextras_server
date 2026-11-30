package com.julianh06.wynnextras_server.webuilder;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class CompatibilityService {
    private static final Logger logger = LoggerFactory.getLogger(CompatibilityService.class);

    private final CompatibilityManifestFactory manifestFactory;
    private final CompatibilityManifestValidator manifestValidator;
    private final CompatibilityManifestStore manifestStore;
    private final WynnBuilderVersionListParser versionListParser;
    private final WynnBuilderUpstreamClient upstreamClient;
    private final Clock clock;
    private final AtomicReference<CompatibilityManifest> current;
    private final AtomicBoolean refreshRunning = new AtomicBoolean();
    private final AtomicBoolean statePersisted;
    private final AtomicReference<String> lastFailure = new AtomicReference<>();
    private final ExecutorService refreshExecutor;
    private final Set<String> validatedVersions = new HashSet<>();

    private volatile String upstreamEtag;
    private volatile String upstreamLastModified;

    public CompatibilityService(
            CompatibilityManifestFactory manifestFactory,
            CompatibilityManifestValidator manifestValidator,
            CompatibilityManifestStore manifestStore,
            WynnBuilderVersionListParser versionListParser,
            WynnBuilderUpstreamClient upstreamClient,
            Clock clock) {
        this.manifestFactory = manifestFactory;
        this.manifestValidator = manifestValidator;
        this.manifestStore = manifestStore;
        this.versionListParser = versionListParser;
        this.upstreamClient = upstreamClient;
        this.clock = clock;
        Optional<CompatibilityManifest> persisted = manifestStore.load();
        this.current = new AtomicReference<>(persisted.orElseGet(manifestFactory::bootstrap));
        this.statePersisted = new AtomicBoolean(persisted.isPresent());
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "webuilder-compatibility-refresh");
            thread.setDaemon(true);
            return thread;
        };
        this.refreshExecutor = new ThreadPoolExecutor(
                1,
                1,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1),
                threadFactory,
                new ThreadPoolExecutor.AbortPolicy());
    }

    public CompatibilityManifest currentManifest() {
        return current.get();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void refreshAfterStartup() {
        submitRefresh();
    }

    @Scheduled(
            fixedDelayString = "${webuilder.compatibility.refresh-interval:PT10M}",
            initialDelayString = "${webuilder.compatibility.refresh-interval:PT10M}")
    public void scheduledRefresh() {
        submitRefresh();
    }

    public void refresh() {
        if (!claimRefresh()) {
            return;
        }
        runClaimedRefresh();
    }

    private void submitRefresh() {
        if (!claimRefresh()) {
            return;
        }
        try {
            refreshExecutor.execute(this::runClaimedRefresh);
        } catch (RejectedExecutionException e) {
            refreshRunning.set(false);
            logRefreshFailure(e);
        }
    }

    private boolean claimRefresh() {
        if (!refreshRunning.compareAndSet(false, true)) {
            logger.debug("Skipping overlapping WEBuilder compatibility refresh");
            return false;
        }
        return true;
    }

    private void runClaimedRefresh() {
        try {
            WynnBuilderUpstreamClient.VersionListResponse response =
                    upstreamClient.fetchVersionList(upstreamEtag, upstreamLastModified);
            if (response.notModified()) {
                acceptConditionalHeaders(response);
                lastFailure.set(null);
                logger.debug("WEBuilder version list is unchanged (HTTP 304)");
                return;
            }

            List<String> candidate = versionListParser.parse(response.body());
            CompatibilityManifest published = current.get();
            List<String> publishedNames = versionNames(published);
            manifestValidator.validateCandidate(candidate, publishedNames);

            Set<String> validatedThisRefresh = new HashSet<>();
            for (int index = publishedNames.size(); index < candidate.size(); index++) {
                String version = candidate.get(index);
                upstreamClient.validateVersion(version);
                validatedThisRefresh.add(version);
            }
            String latestVersion = candidate.get(candidate.size() - 1);
            if (!validatedVersions.contains(latestVersion) && !validatedThisRefresh.contains(latestVersion)) {
                upstreamClient.validateVersion(latestVersion);
                validatedThisRefresh.add(latestVersion);
            }

            if (candidate.equals(publishedNames)) {
                if (!statePersisted.get()) {
                    manifestStore.save(published);
                    statePersisted.set(true);
                }
                validatedVersions.addAll(validatedThisRefresh);
                acceptConditionalHeaders(response);
                lastFailure.set(null);
                logger.debug("WEBuilder version list is unchanged");
                return;
            }

            CompatibilityManifest updated = manifestFactory.create(candidate, clock.instant());
            manifestStore.save(updated);
            statePersisted.set(true);
            current.set(updated);
            validatedVersions.addAll(validatedThisRefresh);
            acceptConditionalHeaders(response);
            lastFailure.set(null);
            logger.info("Published {} new WEBuilder version(s); latest is {} at index {}",
                    candidate.size() - publishedNames.size(),
                    candidate.get(candidate.size() - 1),
                    candidate.size() - 1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logRefreshFailure(e);
        } catch (Exception e) {
            logRefreshFailure(e);
        } finally {
            refreshRunning.set(false);
        }
    }

    @PreDestroy
    public void shutdown() {
        refreshExecutor.shutdownNow();
        try {
            if (!refreshExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                logger.warn("WEBuilder compatibility refresh executor did not terminate cleanly");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void acceptConditionalHeaders(WynnBuilderUpstreamClient.VersionListResponse response) {
        upstreamEtag = response.etag();
        upstreamLastModified = response.lastModified();
    }

    private void logRefreshFailure(Exception exception) {
        String message = conciseMessage(exception);
        String previous = lastFailure.getAndSet(message);
        if (message.equals(previous)) {
            logger.debug("WEBuilder compatibility refresh still failing: {}", message);
        } else {
            logger.warn("WEBuilder compatibility refresh rejected; keeping last-known-good manifest: {}", message);
        }
    }

    private static List<String> versionNames(CompatibilityManifest manifest) {
        return manifest.wynnBuilder().versions().stream()
                .map(CompatibilityManifest.VersionEntry::name)
                .toList();
    }

    private static String conciseMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }
}
