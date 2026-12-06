package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ContractService {

    private final YamlParserService yamlParserService;
    private final ContractsProperties properties;

    public ContractService(
            YamlParserService yamlParserService,
            ContractsProperties properties) {

        this.yamlParserService = yamlParserService;
        this.properties = properties;
    }

    // -----------------------------
    // Validate one service
    // -----------------------------

    public List<String> validate(String service, String version) {

        ContractsProperties.ServiceConfig config =
                getServiceConfig(service);

        String resolvedVersion =
                (version == null || version.isBlank())
                        ? defaultVersion(service, config)
                        : version;

        Map<String, Object> oldContract =
                loadSnapshot(service, config, resolvedVersion);

        Map<String, Object> currentContract =
                loadCurrentContract(service, config);

        return compare(oldContract, currentContract);
    }

    // -----------------------------
    // Look up service configuration
    // -----------------------------

    private ContractsProperties.ServiceConfig getServiceConfig(
            String service) {

        ContractsProperties.ServiceConfig config =
                properties.getServices().get(service);

        if (config == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Unknown service: " + service
                            + ". Configured services: "
                            + properties.getServices().keySet());
        }

        return config;
    }

    private String defaultVersion(
            String service,
            ContractsProperties.ServiceConfig config) {

        if (config.getSnapshots().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No contract snapshots configured for: " + service);
        }

        return config.getSnapshots().get(0).getVersion();
    }

    // -----------------------------
    // Load old contract snapshot
    // -----------------------------

    private Map<String, Object> loadSnapshot(
            String service,
            ContractsProperties.ServiceConfig config,
            String version) {

        ContractsProperties.Snapshot snapshot =
                config.getSnapshots().stream()
                        .filter(s -> version.equals(s.getVersion()))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "No snapshot " + version + " for "
                                        + service + ". Available: "
                                        + config.getSnapshots().stream()
                                        .map(ContractsProperties.Snapshot::getVersion)
                                        .toList()));

        try {
            ClassPathResource resource =
                    new ClassPathResource(snapshot.getFile());

            String content =
                    resource.getContentAsString(StandardCharsets.UTF_8);

            return yamlParserService.parse(content);

        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Cannot read snapshot file: " + snapshot.getFile());
        }
    }

    // -----------------------------
    // Load current (live) contract
    // -----------------------------

    public Map<String, Object> loadCurrentContract(String service) {

        return loadCurrentContract(service, getServiceConfig(service));
    }

    private Map<String, Object> loadCurrentContract(
            String service,
            ContractsProperties.ServiceConfig config) {

        try {
            Map<String, Object> contract =
                    RestClient.builder()
                            .baseUrl(config.getBaseUrl())
                            .build()
                            .get()
                            .uri(config.getApiDocsPath())
                            .accept(MediaType.APPLICATION_JSON)
                            .retrieve()
                            .body(new ParameterizedTypeReference<
                                    Map<String, Object>>() {
                            });

            if (contract == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        service + " returned an empty contract");
            }

            return contract;

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Could not fetch contract for " + service
                            + " from " + config.getBaseUrl()
                            + config.getApiDocsPath()
                            + ": " + e.getMessage());
        }
    }

    // -----------------------------
    // Get paths
    // -----------------------------

    @SuppressWarnings("unchecked")
    public Map<String, Object> getPaths(
            Map<String, Object> contract) {

        return (Map<String, Object>) contract.get("paths");
    }

    // -----------------------------
    // Get all endpoints
    // -----------------------------

    @SuppressWarnings("unchecked")
    public Set<String> getEndpoints(
            Map<String, Object> contract) {

        Map<String, Object> paths =
                getPaths(contract);

        Set<String> endpoints =
                new LinkedHashSet<>();

        for (Map.Entry<String, Object> entry :
                paths.entrySet()) {

            String path = entry.getKey();

            Map<String, Object> methods =
                    (Map<String, Object>) entry.getValue();

            for (String method : methods.keySet()) {

                // Ignore OpenAPI metadata such as parameters
                if (isHttpMethod(method)) {

                    endpoints.add(
                            method.toUpperCase()
                                    + " "
                                    + path
                    );
                }
            }
        }

        return endpoints;
    }

    private boolean isHttpMethod(String method) {

        return switch (method.toLowerCase()) {
            case "get", "post", "put",
                 "patch", "delete",
                 "head", "options",
                 "trace" -> true;

            default -> false;
        };
    }

    // -----------------------------
    // Get operation
    // -----------------------------

    @SuppressWarnings("unchecked")
    public Map<String, Object> getOperation(
            Map<String, Object> contract,
            String path,
            String method) {

        Map<String, Object> paths =
                getPaths(contract);

        Map<String, Object> pathDefinition =
                (Map<String, Object>) paths.get(path);

        if (pathDefinition == null) {
            return null;
        }

        return (Map<String, Object>)
                pathDefinition.get(
                        method.toLowerCase()
                );
    }

    // -----------------------------
    // Resolve the 200 response schema
    // -----------------------------

    @SuppressWarnings("unchecked")
    private Map<String, Object> getResponseSchema(
            Map<String, Object> contract,
            String path,
            String method) {

        Map<String, Object> operation =
                getOperation(contract, path, method);

        if (operation == null) {
            return null;
        }

        Map<String, Object> responses =
                (Map<String, Object>) operation.get("responses");

        if (responses == null) {
            return null;
        }

        // For our MVP, use the 200 response.
        Map<String, Object> response200 =
                (Map<String, Object>) responses.get("200");

        if (response200 == null) {
            return null;
        }

        Map<String, Object> content =
                (Map<String, Object>) response200.get("content");

        if (content == null || content.isEmpty()) {
            return null;
        }

        // Hand-written contracts use application/json,
        // generated ones (springdoc) may use */*
        Object mediaType = content.get("application/json");

        if (mediaType == null) {
            mediaType = content.values().iterator().next();
        }

        if (mediaType == null) {
            return null;
        }

        Map<String, Object> schema =
                (Map<String, Object>)
                        ((Map<String, Object>) mediaType).get("schema");

        return resolveRef(contract, schema);
    }

    // Generated contracts describe schemas as
    // {"$ref": "#/components/schemas/Name"}.
    // Follow the reference so both styles compare equally.
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveRef(
            Map<String, Object> contract,
            Map<String, Object> schema) {

        if (schema == null) {
            return null;
        }

        Object ref = schema.get("$ref");

        if (!(ref instanceof String refString)
                || !refString.startsWith("#/")) {
            return schema;
        }

        Object node = contract;

        for (String part : refString.substring(2).split("/")) {

            if (!(node instanceof Map)) {
                return null;
            }

            node = ((Map<String, Object>) node).get(part);
        }

        return node instanceof Map
                ? (Map<String, Object>) node
                : null;
    }

    // -----------------------------
    // Get response fields
    // -----------------------------

    @SuppressWarnings("unchecked")
    public Map<String, String> getResponseFields(
            Map<String, Object> contract,
            String path,
            String method) {

        Map<String, String> fields = new LinkedHashMap<>();

        Map<String, Object> schema =
                getResponseSchema(contract, path, method);

        if (schema == null) {
            return fields;
        }

        Map<String, Object> properties =
                (Map<String, Object>) schema.get("properties");

        if (properties == null) {
            return fields;
        }

        for (Map.Entry<String, Object> field :
                properties.entrySet()) {

            Map<String, Object> definition =
                    (Map<String, Object>) field.getValue();

            fields.put(
                    field.getKey(),
                    (String) definition.get("type")
            );
        }

        return fields;
    }

    // -----------------------------
    // Get required response fields
    // -----------------------------

    @SuppressWarnings("unchecked")
    public Set<String> getRequiredResponseFields(
            Map<String, Object> contract,
            String path,
            String method) {

        Map<String, Object> schema =
                getResponseSchema(contract, path, method);

        if (schema == null) {
            return new LinkedHashSet<>();
        }

        List<String> required =
                (List<String>) schema.get("required");

        if (required == null) {
            return new LinkedHashSet<>();
        }

        return new LinkedHashSet<>(required);
    }

    // -----------------------------
    // Compare contracts
    // -----------------------------

    public List<String> compare(
            Map<String, Object> oldContract,
            Map<String, Object> currentContract) {

        List<String> breakingChanges =
                new ArrayList<>();

        Set<String> oldEndpoints =
                getEndpoints(oldContract);

        Set<String> currentEndpoints =
                getEndpoints(currentContract);

        // 1. Detect removed endpoints
        for (String oldEndpoint : oldEndpoints) {

            if (!currentEndpoints.contains(oldEndpoint)) {

                breakingChanges.add(
                        "BREAKING: Endpoint removed: "
                                + oldEndpoint
                );
            }
        }

        // 2. Compare endpoints that still exist
        for (String endpoint : oldEndpoints) {

            if (!currentEndpoints.contains(endpoint)) {
                continue;
            }

            String[] parts =
                    endpoint.split(" ", 2);

            String method = parts[0];
            String path = parts[1];

            Map<String, String> oldFields =
                    getResponseFields(
                            oldContract,
                            path,
                            method
                    );

            Map<String, String> currentFields =
                    getResponseFields(
                            currentContract,
                            path,
                            method
                    );

            Set<String> oldRequired =
                    getRequiredResponseFields(
                            oldContract,
                            path,
                            method
                    );

            Set<String> currentRequired =
                    getRequiredResponseFields(
                            currentContract,
                            path,
                            method
                    );

            // 3. Removed fields
            for (String field :
                    oldFields.keySet()) {

                if (!currentFields.containsKey(field)) {

                    breakingChanges.add(
                            "BREAKING: Response field removed: "
                                    + field
                                    + " from "
                                    + endpoint
                    );
                }
            }

            // 4. Changed field types
            for (String field :
                    oldFields.keySet()) {

                if (!currentFields.containsKey(field)) {
                    continue;
                }

                String oldType =
                        oldFields.get(field);

                String currentType =
                        currentFields.get(field);

                if (oldType != null
                        && currentType != null
                        && !oldType.equals(currentType)) {

                    breakingChanges.add(
                            "BREAKING: Response field type changed: "
                                    + field
                                    + " ("
                                    + oldType
                                    + " → "
                                    + currentType
                                    + ")"
                                    + " from "
                                    + endpoint
                    );
                }
            }

            // 5. New required fields
            for (String field :
                    currentRequired) {

                if (!oldRequired.contains(field)) {

                    breakingChanges.add(
                            "BREAKING: New required response field added: "
                                    + field
                                    + " to "
                                    + endpoint
                    );
                }
            }
        }

        return breakingChanges;
    }
}