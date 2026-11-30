package com.julianh06.wynnextras_server.webuilder;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Component
public class CompatibilityManifestFactory {
    public static final List<String> BOOTSTRAP_VERSIONS = List.of(
            "2.0.1.1", "2.0.1.2", "2.0.2.1", "2.0.2.3", "2.0.3.1", "2.0.4.1", "2.0.4.3", "2.0.4.4",
            "2.1.0.0", "2.1.0.1", "2.1.1.0", "2.1.1.1", "2.1.1.2", "2.1.1.3", "2.1.1.4", "2.1.1.5",
            "2.1.1.6", "2.1.1.7", "2.1.2.0", "2.1.3.0", "2.1.3.4", "2.1.4.0", "2.1.5.0", "2.1.6.0",
            "2.2.0.0", "2.2.0.7", "2.2.0.12", "2.2.0.14", "2.2.0.19", "2.2.0.21", "2.2.0.31",
            "2.2.1.0", "2.2.2.0", "2.2.3.0", "2.2.4.0", "2.2.5.0", "2.2.6.0");

    private static final Instant BOOTSTRAP_PUBLISHED_AT = Instant.EPOCH;

    private final CompatibilityProperties properties;

    public CompatibilityManifestFactory(CompatibilityProperties properties) {
        this.properties = properties;
    }

    public CompatibilityManifest bootstrap() {
        return create(BOOTSTRAP_VERSIONS, BOOTSTRAP_PUBLISHED_AT);
    }

    public CompatibilityManifest create(List<String> versionNames, Instant publishedAt) {
        List<CompatibilityManifest.VersionEntry> versions = new ArrayList<>(versionNames.size());
        for (int index = 0; index < versionNames.size(); index++) {
            versions.add(new CompatibilityManifest.VersionEntry(index, versionNames.get(index)));
        }

        CompatibilityManifest.Resources resources = CompatibilityManifest.Resources.defaults();
        String source = properties.getVersionListSource().toString();
        String baseUrl = normalizeBaseUrl(properties.getDataBaseUrl().toString());
        int latestIndex = versions.size() - 1;
        String revision = revision(source, baseUrl, versions, resources);

        return new CompatibilityManifest(
                1,
                revision,
                publishedAt,
                new CompatibilityManifest.WynnBuilderManifest(
                        source, baseUrl, latestIndex, versions, resources));
    }

    public String expectedRevision(CompatibilityManifest manifest) {
        CompatibilityManifest.WynnBuilderManifest wynnBuilder = manifest.wynnBuilder();
        return revision(
                wynnBuilder.versionListSource(),
                wynnBuilder.dataBaseUrl(),
                wynnBuilder.versions(),
                wynnBuilder.resources());
    }

    private static String normalizeBaseUrl(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
    }

    private static String revision(
            String source,
            String baseUrl,
            List<CompatibilityManifest.VersionEntry> versions,
            CompatibilityManifest.Resources resources) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("schemaVersion=1\n")
                .append("versionListSource=").append(source).append('\n')
                .append("dataBaseUrl=").append(baseUrl).append('\n');
        for (CompatibilityManifest.VersionEntry version : versions) {
            canonical.append(version.index()).append('=').append(version.name()).append('\n');
        }
        for (CompatibilityManifest.ResourceDefinition resource : resources.definitions()) {
            canonical.append(resource.name()).append('=').append(resource.path()).append('\n');
        }

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
