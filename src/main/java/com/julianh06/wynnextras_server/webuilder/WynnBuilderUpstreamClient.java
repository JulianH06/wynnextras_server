package com.julianh06.wynnextras_server.webuilder;

public interface WynnBuilderUpstreamClient {
    VersionListResponse fetchVersionList(String etag, String lastModified) throws Exception;

    void validateVersion(String version) throws Exception;

    record VersionListResponse(boolean notModified, String body, String etag, String lastModified) {
        public static VersionListResponse notModified(String etag, String lastModified) {
            return new VersionListResponse(true, null, etag, lastModified);
        }

        public static VersionListResponse content(String body, String etag, String lastModified) {
            return new VersionListResponse(false, body, etag, lastModified);
        }
    }
}
