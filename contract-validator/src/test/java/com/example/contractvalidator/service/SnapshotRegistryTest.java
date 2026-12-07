package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import com.example.contractvalidator.config.ContractsProperties.ServiceConfig;
import com.example.contractvalidator.config.ContractsProperties.Snapshot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Snapshot discovery against the real classpath (src/main/resources/contracts),
 * no Spring context needed.
 */
class SnapshotRegistryTest {

    @Test
    void generatedSnapshotsAreFound_withoutAnyConfigEntry() {
        ContractsProperties properties = properties("warehouse-service");

        List<Snapshot> snapshots = new SnapshotRegistry(properties).snapshotsFor("warehouse-service");

        assertEquals(List.of("1.0.0"), versions(snapshots));
        assertEquals("contracts/warehouse-service/warehouse-v1.0.0.yaml", snapshots.get(0).getFile());
    }

    @Test
    void configEntriesAreMergedWithDiscoveredOnes_sortedByVersion() {
        ContractsProperties properties = properties("product-service");
        properties.getServices().get("product-service").setSnapshots(List.of(
                snapshot("2.0.0", "contracts/product-service/product-v2.yaml"),
                snapshot("1.0.0", "contracts/product-service/product-v1.yaml")));

        List<Snapshot> snapshots = new SnapshotRegistry(properties).snapshotsFor("product-service");

        assertEquals(List.of("1.0.0", "1.1.0", "2.0.0"), versions(snapshots));
        assertEquals("contracts/product-service/product-v1.1.0.yaml", snapshots.get(1).getFile());
    }

    @Test
    void configEntryWins_whenItNamesTheSameVersionAsADiscoveredFile() {
        ContractsProperties properties = properties("product-service");
        properties.getServices().get("product-service").setSnapshots(List.of(
                snapshot("1.1.0", "contracts/product-service/product-v2.yaml")));

        List<Snapshot> snapshots = new SnapshotRegistry(properties).snapshotsFor("product-service");

        assertEquals(List.of("1.1.0"), versions(snapshots));
        assertEquals("contracts/product-service/product-v2.yaml", snapshots.get(0).getFile());
    }

    @Test
    void serviceWithoutSnapshots_hasAnEmptyList() {
        ContractsProperties properties = properties("billing-service");

        assertTrue(new SnapshotRegistry(properties).snapshotsFor("billing-service").isEmpty());
        assertTrue(new SnapshotRegistry(properties).snapshotsFor("not-configured").isEmpty());
    }

    @Test
    void versionsCompareNumerically() {
        assertTrue(SnapshotRegistry.compareVersions("1.10.0", "1.9.0") > 0);
        assertTrue(SnapshotRegistry.compareVersions("2.0.0", "10.0.0") < 0);
        assertEquals(0, SnapshotRegistry.compareVersions("1.1.0", "1.1.0"));
    }

    private static ContractsProperties properties(String service) {
        ContractsProperties properties = new ContractsProperties();
        ServiceConfig config = new ServiceConfig();
        config.setBaseUrl("http://localhost:0");
        properties.getServices().put(service, config);
        return properties;
    }

    private static Snapshot snapshot(String version, String file) {
        Snapshot snapshot = new Snapshot();
        snapshot.setVersion(version);
        snapshot.setFile(file);
        return snapshot;
    }

    private static List<String> versions(List<Snapshot> snapshots) {
        return snapshots.stream().map(Snapshot::getVersion).toList();
    }
}
