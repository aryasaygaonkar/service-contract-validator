package com.example.contractvalidator.service;

import com.example.contractvalidator.config.ContractsProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plain unit tests for the comparison rules: no Spring, no running services.
 * Each test writes an "old" (promised) and a "current" contract in YAML
 * and checks what compare() reports. Run with: ./mvnw test
 */
class ContractServiceTest {

    private final YamlParserService yaml = new YamlParserService();
    private final ContractsProperties properties = new ContractsProperties();
    private final ContractService service =
            new ContractService(yaml, properties, new SnapshotRegistry(properties));

    private List<String> compare(String oldYaml, String currentYaml) {
        Map<String, Object> oldContract = yaml.parse(oldYaml);
        Map<String, Object> currentContract = yaml.parse(currentYaml);
        return service.compare(oldContract, currentContract);
    }

    /** A GET /products/{productId} endpoint whose 200 response has the given fields. */
    private static String productResponse(String fieldsYaml) {
        return """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '200':
                          content:
                            application/json:
                              schema:
                                type: object
                                properties:
                %s""".formatted(fieldsYaml.indent(18));
    }

    // ---------------- responses ----------------

    @Test
    void topLevelTypeChange_keepsTheOriginalMessage() {
        List<String> result = compare(
                productResponse("inStock:\n  type: boolean"),
                productResponse("inStock:\n  type: string"));

        assertEquals(List.of(
                "BREAKING: Response field type changed: inStock (boolean → string)"
                        + " from GET /products/{productId}"), result);
    }

    @Test
    void addingAnOptionalResponseField_isSafe() {
        List<String> result = compare(
                productResponse("inStock:\n  type: boolean"),
                productResponse("inStock:\n  type: boolean\ninStockString:\n  type: string"));

        assertTrue(result.isEmpty(), result.toString());
    }

    @Test
    void nestedFieldTypeChange_isFound() {
        String old = productResponse("""
                dimensions:
                  type: object
                  properties:
                    weightKg:
                      type: number""");
        String current = productResponse("""
                dimensions:
                  type: object
                  properties:
                    weightKg:
                      type: string""");

        assertEquals(List.of(
                "BREAKING: Response field type changed: dimensions.weightKg (number → string)"
                        + " from GET /products/{productId}"), compare(old, current));
    }

    @Test
    void nestedFieldRemoved_isFound() {
        String old = productResponse("""
                dimensions:
                  type: object
                  properties:
                    weightKg:
                      type: number
                    unit:
                      type: string""");
        String current = productResponse("""
                dimensions:
                  type: object
                  properties:
                    weightKg:
                      type: number""");

        assertEquals(List.of(
                "BREAKING: Response field removed: dimensions.unit"
                        + " from GET /products/{productId}"), compare(old, current));
    }

    @Test
    void listItemChange_isFound() {
        String old = productResponse("""
                tags:
                  type: array
                  items:
                    type: string""");
        String current = productResponse("""
                tags:
                  type: array
                  items:
                    type: object
                    properties:
                      label:
                        type: string""");

        assertEquals(List.of(
                "BREAKING: Response field type changed: tags[] (string → object)"
                        + " from GET /products/{productId}"), compare(old, current));
    }

    @Test
    void refsAreFollowed_likeSpringdocWritesThem() {
        String old = productResponse("inStock:\n  type: boolean");
        String current = """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '200':
                          content:
                            '*/*':
                              schema:
                                $ref: '#/components/schemas/Product'
                components:
                  schemas:
                    Product:
                      type: object
                      properties:
                        inStock:
                          type: string
                """;

        assertEquals(1, compare(old, current).size());
    }

    @Test
    void errorResponseBodyChange_isFound() {
        String old = """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '404':
                          content:
                            application/json:
                              schema:
                                type: object
                                properties:
                                  code:
                                    type: string
                                  message:
                                    type: string
                """;
        String current = """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '404':
                          content:
                            application/json:
                              schema:
                                type: object
                                properties:
                                  code:
                                    type: string
                """;

        assertEquals(List.of(
                "BREAKING: Response field removed: message"
                        + " from GET /products/{productId} (404 response)"), compare(old, current));
    }

    @Test
    void successResponseRemoved_isFound() {
        String old = """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '200':
                          description: ok
                """;
        String current = """
                paths:
                  /products/{productId}:
                    get:
                      responses:
                        '404':
                          description: not found
                """;

        assertEquals(List.of(
                "BREAKING: Success response 200 removed from GET /products/{productId}"),
                compare(old, current));
    }

    // ---------------- parameters ----------------

    private static String productsWithParameters(String parametersYaml) {
        return """
                paths:
                  /products:
                    get:
                      parameters:
                %s
                      responses:
                        '200':
                          description: ok
                """.formatted(parametersYaml.indent(8).stripTrailing());
    }

    @Test
    void newRequiredQueryParameter_isBreaking_butOptionalIsNot() {
        String old = productsWithParameters("[]");

        String withRequired = productsWithParameters("""
                - name: category
                  in: query
                  required: true
                  schema:
                    type: string""");
        String withOptional = productsWithParameters("""
                - name: category
                  in: query
                  required: false
                  schema:
                    type: string""");

        assertEquals(List.of(
                "BREAKING: New required query parameter 'category' in GET /products"),
                compare(old, withRequired));
        assertTrue(compare(old, withOptional).isEmpty());
    }

    @Test
    void parameterBecomingRequired_isBreaking() {
        String optional = productsWithParameters("""
                - name: category
                  in: query
                  schema:
                    type: string""");
        String required = productsWithParameters("""
                - name: category
                  in: query
                  required: true
                  schema:
                    type: string""");

        assertEquals(List.of(
                "BREAKING: Optional query parameter 'category' became required in GET /products"),
                compare(optional, required));
        // ...and relaxing it again is safe
        assertTrue(compare(required, optional).isEmpty());
    }

    // ---------------- request body ----------------

    private static String ordersRequest(String propertiesYaml, String requiredYaml) {
        return """
                paths:
                  /orders:
                    post:
                      requestBody:
                        required: true
                        content:
                          application/json:
                            schema:
                              type: object
                              required: %s
                              properties:
                %s
                      responses:
                        '200':
                          description: ok
                """.formatted(requiredYaml, propertiesYaml.indent(18).stripTrailing());
    }

    @Test
    void newRequiredRequestField_isBreaking() {
        String old = ordersRequest("productId:\n  type: string", "[productId]");
        String current = ordersRequest(
                "productId:\n  type: string\ncurrency:\n  type: string",
                "[productId, currency]");

        assertEquals(List.of(
                "BREAKING: New required request field: currency in POST /orders request body"),
                compare(old, current));
    }

    @Test
    void removingARequestField_isSafe() {
        String old = ordersRequest(
                "productId:\n  type: string\nnote:\n  type: string", "[productId]");
        String current = ordersRequest("productId:\n  type: string", "[productId]");

        assertTrue(compare(old, current).isEmpty());
    }

    @Test
    void nestedRequestFieldTypeChange_isBreaking() {
        String old = ordersRequest("""
                shipping:
                  type: object
                  properties:
                    zip:
                      type: string""", "[]");
        String current = ordersRequest("""
                shipping:
                  type: object
                  properties:
                    zip:
                      type: integer""", "[]");

        assertEquals(List.of(
                "BREAKING: Request field type changed: shipping.zip (string → integer)"
                        + " in POST /orders request body"), compare(old, current));
    }

    @Test
    void endpointRemoved_isFound() {
        String old = productResponse("inStock:\n  type: boolean");
        String current = "paths: {}\n";

        assertEquals(List.of("BREAKING: Endpoint removed: GET /products/{productId}"),
                compare(old, current));
    }
}
