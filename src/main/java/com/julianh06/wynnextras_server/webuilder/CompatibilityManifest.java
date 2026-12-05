package com.julianh06.wynnextras_server.webuilder;

import java.time.Instant;
import java.util.List;

public record CompatibilityManifest(
        int schemaVersion,
        String revision,
        Instant publishedAt,
        WynnBuilderManifest wynnBuilder) {

    public CompatibilityManifest {
        if (wynnBuilder == null) {
            throw new IllegalArgumentException("wynnBuilder must not be null");
        }
    }

    public record WynnBuilderManifest(
            String versionListSource,
            String dataBaseUrl,
            int latestIndex,
            List<VersionEntry> versions,
            Resources resources) {

        public WynnBuilderManifest {
            versions = versions == null ? List.of() : List.copyOf(versions);
        }
    }

    public record VersionEntry(int index, String name) {}

    public record Resources(
            String items,
            String aspects,
            String abilityTree,
            String ingredients,
            String recipes,
            String tomes,
            String encodingConstants,
            String majorIds) {

        public static Resources defaults() {
            return new Resources(
                    "items.json",
                    "aspects.json",
                    "atree.json",
                    "ingreds.json",
                    "recipes.json",
                    "tomes.json",
                    "encoding_consts.json",
                    "majid.json");
        }

        public List<ResourceDefinition> definitions() {
            return List.of(
                    new ResourceDefinition("items", items),
                    new ResourceDefinition("aspects", aspects),
                    new ResourceDefinition("abilityTree", abilityTree),
                    new ResourceDefinition("ingredients", ingredients),
                    new ResourceDefinition("recipes", recipes),
                    new ResourceDefinition("tomes", tomes),
                    new ResourceDefinition("encodingConstants", encodingConstants),
                    new ResourceDefinition("majorIds", majorIds));
        }
    }

    public record ResourceDefinition(String name, String path) {}
}
