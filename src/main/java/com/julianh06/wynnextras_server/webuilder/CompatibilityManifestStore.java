package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

@Component
public class CompatibilityManifestStore {
    private static final Logger logger = LoggerFactory.getLogger(CompatibilityManifestStore.class);
    private static final long MAX_STATE_FILE_BYTES = 1024 * 1024;

    private final ObjectMapper objectMapper;
    private final CompatibilityManifestValidator validator;
    private final Path stateFile;

    public CompatibilityManifestStore(
            ObjectMapper objectMapper,
            CompatibilityManifestValidator validator,
            CompatibilityProperties properties) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.stateFile = properties.getStateFile().toAbsolutePath().normalize();
    }

    public Optional<CompatibilityManifest> load() {
        if (!Files.isRegularFile(stateFile)) {
            return Optional.empty();
        }

        try {
            long size = Files.size(stateFile);
            if (size <= 0 || size > MAX_STATE_FILE_BYTES) {
                throw new CompatibilityValidationException("State file has an invalid size: " + size);
            }
            CompatibilityManifest manifest = objectMapper.readValue(stateFile.toFile(), CompatibilityManifest.class);
            validator.validatePersisted(manifest);
            logger.info("Loaded WEBuilder compatibility state with {} versions",
                    manifest.wynnBuilder().versions().size());
            return Optional.of(manifest);
        } catch (Exception e) {
            logger.warn("Ignoring invalid WEBuilder compatibility state {}: {}", stateFile, conciseMessage(e));
            return Optional.empty();
        }
    }

    public void save(CompatibilityManifest manifest) throws IOException {
        Path parent = stateFile.getParent();
        if (parent == null) {
            throw new IOException("State file must have a parent directory: " + stateFile);
        }
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, stateFile.getFileName() + ".", ".tmp");
        boolean moved = false;
        try {
            objectMapper.writeValue(temporary.toFile(), manifest);
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            try {
                Files.move(temporary, stateFile,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, stateFile, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private static String conciseMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }
}
