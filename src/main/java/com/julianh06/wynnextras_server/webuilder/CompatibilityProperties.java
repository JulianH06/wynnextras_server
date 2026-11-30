package com.julianh06.wynnextras_server.webuilder;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "webuilder.compatibility")
public class CompatibilityProperties {
    private URI versionListSource = URI.create("https://wynnbuilder.github.io/js/load_item.js");
    private URI dataBaseUrl = URI.create("https://wynnbuilder.github.io/data/");
    private Path stateFile = Path.of("config/webuilder-compatibility.json");
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration requestTimeout = Duration.ofSeconds(30);
    private int maxVersionListBytes = 256 * 1024;
    private int maxResourceBytes = 64 * 1024 * 1024;

    public URI getVersionListSource() {
        return versionListSource;
    }

    public void setVersionListSource(URI versionListSource) {
        this.versionListSource = versionListSource;
    }

    public URI getDataBaseUrl() {
        return dataBaseUrl;
    }

    public void setDataBaseUrl(URI dataBaseUrl) {
        this.dataBaseUrl = dataBaseUrl;
    }

    public Path getStateFile() {
        return stateFile;
    }

    public void setStateFile(Path stateFile) {
        this.stateFile = stateFile;
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public Duration getRequestTimeout() {
        return requestTimeout;
    }

    public void setRequestTimeout(Duration requestTimeout) {
        this.requestTimeout = requestTimeout;
    }

    public int getMaxVersionListBytes() {
        return maxVersionListBytes;
    }

    public void setMaxVersionListBytes(int maxVersionListBytes) {
        this.maxVersionListBytes = maxVersionListBytes;
    }

    public int getMaxResourceBytes() {
        return maxResourceBytes;
    }

    public void setMaxResourceBytes(int maxResourceBytes) {
        this.maxResourceBytes = maxResourceBytes;
    }
}
