package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import com.example.contractvalidator.config.ContractsProperties.Snapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Knows which contract snapshot file belongs to which version of each service.
 *
 * Snapshots are found on the classpath at startup, so a new version needs no
 * config change: each provider's `./mvnw install` writes
 * contracts/<service>/<name>-v<major.minor.patch>.yaml (e.g. product-v1.1.0.yaml),
 * and the version is read from the file name.
 *
 * Entries listed under contracts.services.<service>.snapshots in application.yml
 * are still honoured, for files that don't follow the naming pattern; when both
 * name the same version, the application.yml entry wins.
 */
@Component
public class SnapshotRegistry {

    private static final Logger log = LoggerFactory.getLogger(SnapshotRegistry.class);

    /** <anything>-v<major.minor.patch>.yaml, capturing the version. */
    private static final Pattern VERSIONED_FILE =
            Pattern.compile(".+-v(\\d+\\.\\d+\\.\\d+)\\.yaml");

    private final Map<String, List<Snapshot>> snapshotsByService = new LinkedHashMap<>();

    public SnapshotRegistry(ContractsProperties properties) {

        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

        properties.getServices().forEach((service, config) -> {

            List<Snapshot> snapshots =
                    merge(service, discover(service, resolver), config.getSnapshots());

            snapshotsByService.put(service, snapshots);

            log.info("Contract snapshots for {}: {}", service,
                    snapshots.stream().map(Snapshot::getVersion).toList());
        });
    }

    /** All snapshots of a service, oldest version first. Empty if there are none. */
    public List<Snapshot> snapshotsFor(String service) {
        return snapshotsByService.getOrDefault(service, List.of());
    }

    // Files on the classpath under contracts/<service>/ whose names carry a version.
    private List<Snapshot> discover(String service, ResourcePatternResolver resolver) {

        String folder = "contracts/" + service + "/";
        List<Snapshot> found = new ArrayList<>();

        try {
            for (Resource resource : resolver.getResources("classpath*:" + folder + "*.yaml")) {

                String fileName = resource.getFilename();
                Matcher match = fileName == null ? null : VERSIONED_FILE.matcher(fileName);

                if (match != null && match.matches()) {
                    found.add(snapshot(match.group(1), folder + fileName));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Cannot scan the classpath for snapshots in " + folder, e);
        }

        return found;
    }

    // Discovered files plus application.yml entries, one per version, sorted by version.
    private List<Snapshot> merge(String service, List<Snapshot> discovered, List<Snapshot> configured) {

        Map<String, Snapshot> byVersion = new LinkedHashMap<>();

        discovered.forEach(snapshot -> byVersion.put(snapshot.getVersion(), snapshot));

        for (Snapshot snapshot : configured) {
            Snapshot replaced = byVersion.put(snapshot.getVersion(), snapshot);

            if (replaced != null && !replaced.getFile().equals(snapshot.getFile())) {
                log.warn("{} {}: using {} from application.yml instead of {}",
                        service, snapshot.getVersion(), snapshot.getFile(), replaced.getFile());
            }
        }

        List<Snapshot> merged = new ArrayList<>(byVersion.values());
        merged.sort((a, b) -> compareVersions(a.getVersion(), b.getVersion()));

        return merged;
    }

    /** Compares versions number by number, so 1.10.0 comes after 1.9.0. */
    static int compareVersions(String a, String b) {

        String[] left = a.split("\\.");
        String[] right = b.split("\\.");

        for (int i = 0; i < Math.max(left.length, right.length); i++) {

            int l = i < left.length ? number(left[i]) : 0;
            int r = i < right.length ? number(right[i]) : 0;

            if (l != r) {
                return Integer.compare(l, r);
            }
        }

        return a.compareTo(b);
    }

    private static int number(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Snapshot snapshot(String version, String file) {
        Snapshot snapshot = new Snapshot();
        snapshot.setVersion(version);
        snapshot.setFile(file);
        return snapshot;
    }
}
