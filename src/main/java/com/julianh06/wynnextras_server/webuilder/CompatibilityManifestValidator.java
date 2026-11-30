package com.julianh06.wynnextras_server.webuilder;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class CompatibilityManifestValidator {
    private final CompatibilityProperties properties;
    private final CompatibilityManifestFactory factory;
    private final WynnBuilderVersionListParser versionListParser;

    public CompatibilityManifestValidator(
            CompatibilityProperties properties,
            CompatibilityManifestFactory factory,
            WynnBuilderVersionListParser versionListParser) {
        this.properties = properties;
        this.factory = factory;
        this.versionListParser = versionListParser;
    }

    public void validateCandidate(List<String> candidate, List<String> published)
            throws CompatibilityValidationException {
        versionListParser.validateVersions(candidate);
        validateBootstrapPrefix(candidate);
        if (candidate.size() < published.size()) {
            throw new CompatibilityValidationException("Version list removed "
                    + (published.size() - candidate.size()) + " published entries");
        }
        for (int index = 0; index < published.size(); index++) {
            if (!published.get(index).equals(candidate.get(index))) {
                throw new CompatibilityValidationException("Append-only violation at index " + index
                        + ": published=" + published.get(index) + ", candidate=" + candidate.get(index));
            }
        }
    }

    public void validatePersisted(CompatibilityManifest manifest) throws CompatibilityValidationException {
        if (manifest == null || manifest.wynnBuilder() == null) {
            throw new CompatibilityValidationException("Persisted manifest is empty");
        }
        if (manifest.schemaVersion() != 1) {
            throw new CompatibilityValidationException("Unsupported manifest schema: " + manifest.schemaVersion());
        }
        if (manifest.revision() == null || manifest.publishedAt() == null) {
            throw new CompatibilityValidationException("Persisted manifest metadata is incomplete");
        }

        CompatibilityManifest.WynnBuilderManifest wynnBuilder = manifest.wynnBuilder();
        if (!properties.getVersionListSource().toString().equals(wynnBuilder.versionListSource())) {
            throw new CompatibilityValidationException("Persisted version-list source does not match configuration");
        }
        String expectedBaseUrl = properties.getDataBaseUrl().toString();
        if (!expectedBaseUrl.endsWith("/")) {
            expectedBaseUrl += "/";
        }
        if (!expectedBaseUrl.equals(wynnBuilder.dataBaseUrl())) {
            throw new CompatibilityValidationException("Persisted data base URL does not match configuration");
        }
        if (!CompatibilityManifest.Resources.defaults().equals(wynnBuilder.resources())) {
            throw new CompatibilityValidationException("Persisted resource mapping is not supported");
        }
        if (wynnBuilder.latestIndex() != wynnBuilder.versions().size() - 1) {
            throw new CompatibilityValidationException("Persisted latestIndex is inconsistent");
        }

        List<String> names = new ArrayList<>(wynnBuilder.versions().size());
        for (int index = 0; index < wynnBuilder.versions().size(); index++) {
            CompatibilityManifest.VersionEntry entry = wynnBuilder.versions().get(index);
            if (entry == null || entry.index() != index) {
                throw new CompatibilityValidationException("Persisted version index is inconsistent at " + index);
            }
            names.add(entry.name());
        }
        versionListParser.validateVersions(names);
        validateBootstrapPrefix(names);
        if (!factory.expectedRevision(manifest).equals(manifest.revision())) {
            throw new CompatibilityValidationException("Persisted revision does not match manifest content");
        }
    }

    private static void validateBootstrapPrefix(List<String> versions) throws CompatibilityValidationException {
        List<String> bootstrap = CompatibilityManifestFactory.BOOTSTRAP_VERSIONS;
        if (versions.size() < bootstrap.size()) {
            throw new CompatibilityValidationException("Version list is shorter than the embedded bootstrap prefix");
        }
        for (int index = 0; index < bootstrap.size(); index++) {
            if (!bootstrap.get(index).equals(versions.get(index))) {
                throw new CompatibilityValidationException("Bootstrap prefix mismatch at index " + index);
            }
        }
    }
}
