package com.noads.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Resolves the on-disk storage layout once at startup.
 *
 * Spring Boot owns the filesystem layout, not Python (per business-layer §7.3).
 * Datasets and per-session output directories are anchored under
 * `noads.storage.root`. Storage paths handed to Python over `/internal/run`
 * are always absolute and pre-created.
 *
 * Directory creation happens inside the @Bean factory method itself (called
 * once at registration), not from @PostConstruct — calling a @Bean method
 * from a lifecycle callback on the same @Configuration class triggers
 * Spring Boot 3's circular-reference guard.
 */
@Configuration
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    private final NoadsProperties props;

    public StorageConfig(NoadsProperties props) {
        this.props = props;
    }

    @Bean
    public StoragePaths storagePaths() throws IOException {
        Path root = Paths.get(props.getStorage().getRoot()).toAbsolutePath().normalize();
        Path datasets = root.resolve(props.getStorage().getDatasetsSubdir());
        Path sessions = root.resolve(props.getStorage().getSessionsSubdir());
        Files.createDirectories(root);
        Files.createDirectories(datasets);
        Files.createDirectories(sessions);
        log.info("[storage] layout ready: root={} datasets={} sessions={}",
                root, datasets, sessions);
        return new StoragePaths(root, datasets, sessions);
    }

    /**
     * Holds the three top-level absolute paths Spring Boot uses everywhere.
     * Per-project / per-dataset / per-session subdirs are derived in services.
     */
    public record StoragePaths(Path root, Path datasets, Path sessions) {
    }
}
