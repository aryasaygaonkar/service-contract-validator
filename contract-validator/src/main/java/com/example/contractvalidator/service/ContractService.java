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
    private final SnapshotRegistry snapshotRegistry;

    public ContractService(
            YamlParserService yamlParserService,
            ContractsProperties properties,
            SnapshotRegistry snapshotRegistry) {

        this.yamlParserService = yamlParserService;
        this.properties = properties;
        this.snapshotRegistry = snapshotRegistry;
    }

    // -----------------------------
    // Validate one service
    // -----------------------------

    public List<String> validate(String service, String version) {

        ContractsProperties.ServiceConfig config =
                getServiceConfig(service);

        String resolvedVersion =
                (version == null || version.isBlank())
                        ? defaultVersion(service)
                        : version;

        Map<String, Object> oldContract =
                loadSnapshot(service, resolvedVersion);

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

    // The oldest version that has a snapshot.
    private String defaultVersion(String service) {

        List<ContractsProperties.Snapshot> snapshots =
                snapshotRegistry.snapshotsFor(service);

        if (snapshots.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No contract snapshots found for: " + service);
        }

        return snapshots.get(0).getVersion();
    }

    // -----------------------------
    // Load old contract snapshot
    // -----------------------------

    private Map<String, Object> loadSnapshot(
            String service,
            String version) {

        List<ContractsProperties.Snapshot> snapshots =
                snapshotRegistry.snapshotsFor(service);

        ContractsProperties.Snapshot snapshot =
                snapshots.stream()
                        .filter(s -> version.equals(s.getVersion()))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "No snapshot " + version + " for "
                                        + service + ". Available: "
                                        + snapshots.stream()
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

    // =====================================================
    // Reading a contract
    // =====================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> getPaths(Map<String, Object> contract) {

        Object paths = contract == null ? null : contract.get("paths");

        return paths instanceof Map
                ? (Map<String, Object>) paths
                : Map.of();
    }

    /** Every endpoint as "METHOD /path", e.g. "GET /products/{productId}". */
    @SuppressWarnings("unchecked")
    public Set<String> getEndpoints(Map<String, Object> contract) {

        Set<String> endpoints = new LinkedHashSet<>();

        for (Map.Entry<String, Object> entry : getPaths(contract).entrySet()) {

            if (!(entry.getValue() instanceof Map)) {
                continue;
            }

            Map<String, Object> methods = (Map<String, Object>) entry.getValue();

            for (String method : methods.keySet()) {

                // Skip non-endpoint keys such as "parameters" or "summary"
                if (isHttpMethod(method)) {
                    endpoints.add(method.toUpperCase() + " " + entry.getKey());
                }
            }
        }

        return endpoints;
    }

    private boolean isHttpMethod(String method) {

        return switch (method.toLowerCase()) {
            case "get", "post", "put", "patch", "delete",
                 "head", "options", "trace" -> true;
            default -> false;
        };
    }

    /** The section describing one endpoint, e.g. the "get" under "/products/{productId}". */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getOperation(
            Map<String, Object> contract,
            String path,
            String method) {

        Map<String, Object> pathItem = asMap(getPaths(contract).get(path));

        return pathItem == null
                ? null
                : asMap(pathItem.get(method.toLowerCase()));
    }

    /**
     * Generated contracts (springdoc) point to shared definitions:
     * {"$ref": "#/components/schemas/Product"}. Follow the pointer
     * so hand-written and generated contracts can be compared the same way.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveRef(
            Map<String, Object> contract,
            Map<String, Object> node) {

        // A pointer can lead to another pointer, so follow a few hops at most.
        for (int hop = 0; node != null && hop < 10; hop++) {

            if (!(node.get("$ref") instanceof String ref) || !ref.startsWith("#/")) {
                return node;
            }

            Object target = contract;

            for (String part : ref.substring(2).split("/")) {
                target = target instanceof Map
                        ? ((Map<String, Object>) target).get(part)
                        : null;
            }

            node = asMap(target);
        }

        return node;
    }

    /** The JSON schema inside a "content" block (request body or response). */
    private Map<String, Object> contentSchema(
            Map<String, Object> contract,
            Map<String, Object> holder) {

        Map<String, Object> content = holder == null ? null : asMap(holder.get("content"));

        if (content == null || content.isEmpty()) {
            return null;
        }

        // Hand-written contracts use application/json, springdoc may use */*
        Map<String, Object> mediaType = asMap(content.get("application/json"));

        if (mediaType == null) {
            mediaType = asMap(content.values().iterator().next());
        }

        return mediaType == null
                ? null
                : resolveRef(contract, asMap(mediaType.get("schema")));
    }

    /** Path-level and endpoint-level parameters, keyed by "in:name" (e.g. "query:category"). */
    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> getParameters(
            Map<String, Object> contract,
            String path,
            Map<String, Object> operation) {

        List<Object> declared = new ArrayList<>();

        Map<String, Object> pathItem = asMap(getPaths(contract).get(path));

        if (pathItem != null && pathItem.get("parameters") instanceof List<?> pathLevel) {
            declared.addAll(pathLevel);
        }

        if (operation != null && operation.get("parameters") instanceof List<?> endpointLevel) {
            declared.addAll(endpointLevel);
        }

        Map<String, Map<String, Object>> parameters = new LinkedHashMap<>();

        for (Object item : declared) {

            Map<String, Object> parameter = resolveRef(contract, asMap(item));

            if (parameter != null) {
                // Endpoint-level entries come last, so they override path-level ones.
                parameters.put(parameter.get("in") + ":" + parameter.get("name"), parameter);
            }
        }

        return parameters;
    }

    /** Responses keyed by status code as text ("200", "404"), whatever the source format. */
    private Map<String, Object> getResponses(Map<String, Object> operation) {

        Map<String, Object> byStatus = new LinkedHashMap<>();

        // YAML may read an unquoted 200 as a number, JSON always as text,
        // so read the keys as plain objects and turn them into text.
        if (operation != null && operation.get("responses") instanceof Map<?, ?> responses) {
            for (Map.Entry<?, ?> entry : responses.entrySet()) {
                byStatus.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }

        return byStatus;
    }

    // =====================================================
    // Comparing two contracts
    // =====================================================

    /** Data the provider SENDS (response) or RECEIVES (request): the rules are opposite. */
    private enum Direction { RESPONSE, REQUEST }

    /** Guard against schemas that refer to themselves (e.g. a category with sub-categories). */
    private static final int MAX_DEPTH = 20;

    /**
     * Lists every change in currentContract that would break a consumer
     * written against oldContract. Empty list = compatible.
     *
     * Rule of thumb: a provider may SEND more and ASK for less,
     * but never send less or demand more.
     */
    public List<String> compare(
            Map<String, Object> oldContract,
            Map<String, Object> currentContract) {

        List<String> breaking = new ArrayList<>();

        Set<String> currentEndpoints = getEndpoints(currentContract);

        for (String endpoint : getEndpoints(oldContract)) {

            // 1. An endpoint consumers call has disappeared
            if (!currentEndpoints.contains(endpoint)) {
                breaking.add("BREAKING: Endpoint removed: " + endpoint);
                continue;
            }

            String[] parts = endpoint.split(" ", 2);
            String method = parts[0];
            String path = parts[1];

            Map<String, Object> oldOperation = getOperation(oldContract, path, method);
            Map<String, Object> currentOperation = getOperation(currentContract, path, method);

            // 2. What consumers must send
            compareParameters(oldContract, oldOperation, currentContract, currentOperation,
                    path, endpoint, breaking);
            compareRequestBody(oldContract, oldOperation, currentContract, currentOperation,
                    endpoint, breaking);

            // 3. What consumers get back, for every status code (200, 404, ...)
            compareResponses(oldContract, oldOperation, currentContract, currentOperation,
                    endpoint, breaking);
        }

        return breaking;
    }

    // ---------- parameters (path / query / header) ----------

    private void compareParameters(
            Map<String, Object> oldContract, Map<String, Object> oldOperation,
            Map<String, Object> currentContract, Map<String, Object> currentOperation,
            String path, String endpoint, List<String> breaking) {

        Map<String, Map<String, Object>> oldParameters =
                getParameters(oldContract, path, oldOperation);
        Map<String, Map<String, Object>> currentParameters =
                getParameters(currentContract, path, currentOperation);

        // A parameter the provider no longer reads is harmless: old consumers
        // still send it and it is ignored. So only look at current parameters.
        for (Map.Entry<String, Map<String, Object>> entry : currentParameters.entrySet()) {

            Map<String, Object> current = entry.getValue();
            Map<String, Object> old = oldParameters.get(entry.getKey());

            String name = current.get("in") + " parameter '" + current.get("name") + "'";
            boolean requiredNow = isTrue(current.get("required"));

            if (old == null) {
                // Old consumers don't know about it, so they won't send it
                if (requiredNow) {
                    breaking.add("BREAKING: New required " + name + " in " + endpoint);
                }
                continue;
            }

            if (requiredNow && !isTrue(old.get("required"))) {
                breaking.add("BREAKING: Optional " + name + " became required in " + endpoint);
            }

            compareSchemas(
                    oldContract, asMap(old.get("schema")),
                    currentContract, asMap(current.get("schema")),
                    name, Direction.REQUEST, " in " + endpoint, breaking, 0);
        }
    }

    // ---------- request body ----------

    private void compareRequestBody(
            Map<String, Object> oldContract, Map<String, Object> oldOperation,
            Map<String, Object> currentContract, Map<String, Object> currentOperation,
            String endpoint, List<String> breaking) {

        Map<String, Object> oldBody = oldOperation == null
                ? null : resolveRef(oldContract, asMap(oldOperation.get("requestBody")));
        Map<String, Object> currentBody = currentOperation == null
                ? null : resolveRef(currentContract, asMap(currentOperation.get("requestBody")));

        // The provider no longer reads a body: old consumers sending one are fine
        if (currentBody == null) {
            return;
        }

        boolean requiredNow = isTrue(currentBody.get("required"));

        if (oldBody == null) {
            if (requiredNow) {
                breaking.add("BREAKING: Request body is now required in " + endpoint);
            }
            return;
        }

        if (requiredNow && !isTrue(oldBody.get("required"))) {
            breaking.add("BREAKING: Optional request body became required in " + endpoint);
        }

        compareSchemas(
                oldContract, contentSchema(oldContract, oldBody),
                currentContract, contentSchema(currentContract, currentBody),
                "", Direction.REQUEST, " in " + endpoint + " request body", breaking, 0);
    }

    // ---------- responses ----------

    private void compareResponses(
            Map<String, Object> oldContract, Map<String, Object> oldOperation,
            Map<String, Object> currentContract, Map<String, Object> currentOperation,
            String endpoint, List<String> breaking) {

        Map<String, Object> oldResponses = getResponses(oldOperation);
        Map<String, Object> currentResponses = getResponses(currentOperation);

        for (String status : oldResponses.keySet()) {

            Map<String, Object> oldResponse =
                    resolveRef(oldContract, asMap(oldResponses.get(status)));
            Map<String, Object> currentResponse =
                    resolveRef(currentContract, asMap(currentResponses.get(status)));

            if (currentResponse == null) {
                // A success response vanishing is breaking. An error response that is
                // no longer documented is not flagged: springdoc only documents error
                // responses when the code annotates them, so this would be noise.
                if (status.startsWith("2")) {
                    breaking.add("BREAKING: Success response " + status
                            + " removed from " + endpoint);
                }
                continue;
            }

            String where = " from " + endpoint
                    + ("200".equals(status) ? "" : " (" + status + " response)");

            compareSchemas(
                    oldContract, contentSchema(oldContract, oldResponse),
                    currentContract, contentSchema(currentContract, currentResponse),
                    "", Direction.RESPONSE, where, breaking, 0);
        }
    }

    // ---------- one schema against another, all the way down ----------

    /**
     * Compares two schemas and walks into nested objects and list items,
     * so a change deep inside (e.g. dimensions.weightKg) is found too.
     *
     * @param fieldPath where we are, e.g. "dimensions.weightKg" or "tags[]"
     * @param where     text appended to every message, e.g. " from GET /products/{productId}"
     */
    private void compareSchemas(
            Map<String, Object> oldContract, Map<String, Object> oldSchema,
            Map<String, Object> currentContract, Map<String, Object> currentSchema,
            String fieldPath, Direction direction, String where,
            List<String> breaking, int depth) {

        oldSchema = resolveRef(oldContract, oldSchema);
        currentSchema = resolveRef(currentContract, currentSchema);

        if (oldSchema == null || currentSchema == null || depth > MAX_DEPTH) {
            return;
        }

        String side = direction == Direction.RESPONSE ? "Response" : "Request";
        String oldType = typeOf(oldSchema);
        String currentType = typeOf(currentSchema);

        // A type change breaks both directions
        if (oldType != null && currentType != null && !oldType.equals(currentType)) {
            breaking.add("BREAKING: " + side + " field type changed: "
                    + (fieldPath.isEmpty() ? "(whole body)" : fieldPath)
                    + " (" + oldType + " → " + currentType + ")" + where);
            return; // what's inside is no longer comparable
        }

        // Lists: compare what each item looks like
        if ("array".equals(currentType != null ? currentType : oldType)) {
            compareSchemas(
                    oldContract, asMap(oldSchema.get("items")),
                    currentContract, asMap(currentSchema.get("items")),
                    fieldPath + "[]", direction, where, breaking, depth + 1);
            return;
        }

        Map<String, Object> oldFields = asMap(oldSchema.get("properties"));
        Map<String, Object> currentFields = asMap(currentSchema.get("properties"));

        if (oldFields == null && currentFields == null) {
            return; // a plain value (string, number, ...): nothing inside
        }

        if (oldFields == null) {
            oldFields = Map.of();
        }
        if (currentFields == null) {
            currentFields = Map.of();
        }

        Set<String> oldRequired = requiredOf(oldSchema);
        Set<String> currentRequired = requiredOf(currentSchema);

        if (direction == Direction.RESPONSE) {

            // Consumers may read any field they were promised
            for (String field : oldFields.keySet()) {

                String child = join(fieldPath, field);

                if (!currentFields.containsKey(field)) {
                    breaking.add("BREAKING: Response field removed: " + child + where);
                    continue;
                }

                compareSchemas(
                        oldContract, asMap(oldFields.get(field)),
                        currentContract, asMap(currentFields.get(field)),
                        child, direction, where, breaking, depth + 1);
            }

            for (String field : currentRequired) {
                if (!oldRequired.contains(field)) {
                    breaking.add("BREAKING: New required response field added: "
                            + join(fieldPath, field) + where);
                }
            }

        } else {

            // Consumers only send the fields they knew about.
            // Removed request fields are harmless (they're ignored);
            // newly REQUIRED ones are what break old consumers.
            for (String field : currentFields.keySet()) {

                String child = join(fieldPath, field);
                boolean requiredNow = currentRequired.contains(field);

                if (!oldFields.containsKey(field)) {
                    if (requiredNow) {
                        breaking.add("BREAKING: New required request field: " + child + where);
                    }
                    continue;
                }

                if (requiredNow && !oldRequired.contains(field)) {
                    breaking.add("BREAKING: Request field became required: " + child + where);
                }

                compareSchemas(
                        oldContract, asMap(oldFields.get(field)),
                        currentContract, asMap(currentFields.get(field)),
                        child, direction, where, breaking, depth + 1);
            }
        }
    }

    // ---------- small helpers ----------

    /** "string", "integer", "object", "array", ... (handles OpenAPI 3.1's ["string","null"]). */
    private String typeOf(Map<String, Object> schema) {

        Object type = schema.get("type");

        if (type instanceof String text) {
            return text;
        }

        if (type instanceof List<?> types) {
            for (Object candidate : types) {
                if (!"null".equals(candidate)) {
                    return String.valueOf(candidate);
                }
            }
        }

        if (schema.containsKey("properties")) {
            return "object";
        }

        if (schema.containsKey("items")) {
            return "array";
        }

        return null;
    }

    private Set<String> requiredOf(Map<String, Object> schema) {

        Set<String> required = new LinkedHashSet<>();

        if (schema.get("required") instanceof List<?> names) {
            names.forEach(name -> required.add(String.valueOf(name)));
        }

        return required;
    }

    private static String join(String parent, String field) {
        return parent.isEmpty() ? field : parent + "." + field;
    }

    private static boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }
}
