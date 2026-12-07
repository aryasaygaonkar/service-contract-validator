package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Finds out which provider contract versions each consumer depends on
 * by asking the running consumer itself (GET /actuator/info).
 *
 * The consumer fills those versions in from its own pom.xml at build time,
 * so what is checked is always what is actually built and deployed,
 * instead of a hand-maintained registry file that can drift.
 */
@Service
public class DependencyDiscoveryService {

    /** One consumer -> provider@version edge. */
    public record Dependency(String consumer, String service, String version) {
    }

    /** Result of asking one consumer: its dependencies, or why we could not get them. */
    public record Discovery(String consumer, List<Dependency> dependencies, String error) {
    }

    private static final String INFO_KEY = "contract-dependencies";

    private final ContractsProperties properties;

    public DependencyDiscoveryService(ContractsProperties properties) {
        this.properties = properties;
    }

    /** All configured consumers, or only the one given. */
    public List<Discovery> discover(String consumer) {

        Map<String, ContractsProperties.ConsumerConfig> consumers =
                properties.getConsumers();

        if (consumer != null && !consumer.isBlank()) {

            ContractsProperties.ConsumerConfig config = consumers.get(consumer);

            if (config == null) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Unknown consumer: " + consumer
                                + ". Configured consumers: " + consumers.keySet());
            }

            return List.of(discoverOne(consumer, config));
        }

        List<Discovery> all = new ArrayList<>();

        consumers.forEach((name, config) -> all.add(discoverOne(name, config)));

        return all;
    }

    @SuppressWarnings("unchecked")
    private Discovery discoverOne(
            String consumer,
            ContractsProperties.ConsumerConfig config) {

        Map<String, Object> info;

        try {
            info = RestClient.builder()
                    .baseUrl(config.getBaseUrl())
                    .build()
                    .get()
                    .uri(config.getInfoPath())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });

        } catch (RestClientException e) {
            return new Discovery(consumer, List.of(),
                    "Could not read dependencies of " + consumer + " from "
                            + config.getBaseUrl() + config.getInfoPath()
                            + ": " + e.getMessage());
        }

        Object declared = info == null ? null : info.get(INFO_KEY);

        if (!(declared instanceof Map<?, ?> versions) || versions.isEmpty()) {
            return new Discovery(consumer, List.of(),
                    consumer + " does not publish '" + INFO_KEY
                            + "' in " + config.getInfoPath());
        }

        List<Dependency> dependencies = new ArrayList<>();

        ((Map<String, Object>) versions).forEach((service, version) ->
                dependencies.add(new Dependency(
                        consumer, service, String.valueOf(version))));

        return new Discovery(consumer, dependencies, null);
    }
}
