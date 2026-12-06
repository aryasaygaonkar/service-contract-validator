package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads the dependency registry once at startup:
 * which service depends on which contract version of which other service.
 * Fails fast if the registry points at something that is not configured.
 */
@Service
public class RegistryService {

    public record Dependency(String consumer, String service, String version) {
    }

    private final List<Dependency> dependencies;

    @SuppressWarnings("unchecked")
    public RegistryService(
            YamlParserService yamlParserService,
            ContractsProperties properties) {

        Map<String, Object> root;

        try {
            ClassPathResource resource =
                    new ClassPathResource(properties.getRegistry());

            root = yamlParserService.parse(
                    resource.getContentAsString(StandardCharsets.UTF_8));

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Cannot read dependency registry: "
                            + properties.getRegistry(), e);
        }

        List<Dependency> loaded = new ArrayList<>();

        Map<String, Object> consumers =
                (Map<String, Object>) root.get("services");

        if (consumers != null) {

            for (Map.Entry<String, Object> consumer :
                    consumers.entrySet()) {

                Map<String, Object> definition =
                        (Map<String, Object>) consumer.getValue();

                List<Map<String, Object>> declared =
                        (List<Map<String, Object>>)
                                definition.get("dependencies");

                if (declared == null) {
                    continue;
                }

                for (Map<String, Object> dependency : declared) {

                    loaded.add(new Dependency(
                            consumer.getKey(),
                            String.valueOf(dependency.get("service")),
                            String.valueOf(dependency.get("contractVersion"))
                    ));
                }
            }
        }

        verifyAgainstConfig(loaded, properties);

        this.dependencies = List.copyOf(loaded);
    }

    private void verifyAgainstConfig(
            List<Dependency> loaded,
            ContractsProperties properties) {

        for (Dependency dependency : loaded) {

            ContractsProperties.ServiceConfig config =
                    properties.getServices().get(dependency.service());

            boolean known = config != null
                    && config.getSnapshots().stream().anyMatch(
                    snapshot -> dependency.version()
                            .equals(snapshot.getVersion()));

            if (!known) {
                throw new IllegalStateException(
                        "Registry: " + dependency.consumer()
                                + " depends on " + dependency.service()
                                + "@" + dependency.version()
                                + ", which has no matching entry under"
                                + " contracts.services in application.yml");
            }
        }
    }

    /** All dependencies, or only those of one consumer when given. */
    public List<Dependency> getDependencies(String consumer) {

        if (consumer == null || consumer.isBlank()) {
            return dependencies;
        }

        return dependencies.stream()
                .filter(d -> d.consumer().equals(consumer))
                .toList();
    }
}
