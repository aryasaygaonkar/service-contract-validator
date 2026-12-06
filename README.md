# Service Contract Validator

A small Spring Boot project that detects **breaking API changes** between microservices. It compares each service's live OpenAPI spec against a stored contract snapshot, and can check every dependency of every consumer at the version that consumer was actually built against.

## Modules

| Module | Port | Purpose |
| --- | --- | --- |
| `order-service` | 8081 | Creates orders; calls product and warehouse services through their client jars |
| `warehouse/warehouse-service` | 8082 | `GET /warehouses/{warehouseId}` |
| `product/product-service` | 8083 | `GET /products/{productId}` |
| `contract-validator` | 8090 | Validates live contracts against snapshots |

### Versioned api / client / service modules

Each provider (`product`, `warehouse`) is a Maven multi-module project, released under one version:

```
product/
├── pom.xml            parent: version 1.0.0, packaging pom
├── product-api/       Product DTO only (the contract in Java form)
├── product-client/    ProductClient (Spring HTTP interface), depends on product-api
└── product-service/   the Spring Boot app, depends on product-api
```

`order-service` does not keep its own copies of `Product` / `Warehouse`. It depends on
`product-client` and `warehouse-client` at pinned versions (`product.version`, `warehouse.version`
in its `pom.xml`), the same way teams consume each other's jars from Nexus/Artifactory.
Here the local Maven repository (`~/.m2`) plays that role: `./mvnw install` publishes a version.

Pinning protects compile time only. If `product-service` is deployed at a newer, breaking
version while `order-service` still uses the old client, both compile fine and the call fails
at runtime. That is the gap the contract validator closes.

## How it works

Everything the validator needs is in `contract-validator/src/main/resources/`:

- `application.yml` lists the services that can be validated: base URL and the contract snapshots available for each.
- `contracts/` holds the snapshot files (OpenAPI YAML).
- `application.yml` also lists the **consumers** to check (e.g. `order-service`). Their pinned versions are **not** written by hand anywhere: each consumer publishes them at `GET /actuator/info` under `contract-dependencies`, and Maven fills them in from the consumer's own `pom.xml` (`<product.version>`, `<warehouse.version>`) at build time. Upgrading a client jar in the pom automatically changes what the validator checks, so the two can't drift.

### What counts as breaking

Rule of thumb: a provider may **send more and ask for less**, but never send less or demand more.

Checked for every endpoint in the snapshot, **all the way into nested objects and list items**
(changes are reported with their full path, e.g. `dimensions.weightKg` or `tags[]`):

| Area | Breaking | Safe |
| --- | --- | --- |
| Endpoints | endpoint (method + path) removed | new endpoint |
| Responses (every status code the snapshot documents: 200, 404, ...) | field removed, field type changed, new required field, a success (2xx) response removed | new optional field |
| Parameters (path / query / header) | new required parameter, optional parameter becomes required, type changed | new optional parameter, parameter removed, required becomes optional |
| Request body | body becomes required, new required field, optional field becomes required, type changed | field removed, new optional field |

Error responses are only compared when both the snapshot and the live contract document them
(springdoc documents error responses only when the controller is annotated for them).

The rules are covered by unit tests in `contract-validator/src/test/.../ContractServiceTest.java`
(`cd contract-validator && ./mvnw test`).

### Errors from order-service

`POST /orders` returns a proper status and a JSON body `{"status", "error", "message"}`:

| Status | When |
| --- | --- |
| 404 | unknown `productId` |
| 409 | product out of stock |
| 502 | product/warehouse service down, or it returned a response order-service can't read (e.g. a breaking contract change) |
| 500 | anything else (a bug in order-service, e.g. a product pointing at a missing warehouse) |

## Endpoints

| Endpoint | Description |
| --- | --- |
| `GET /contracts/{service}/validate` | List breaking changes for one service. Optional `?version=`, defaults to the first snapshot configured |
| `GET /contracts/{service}/current` | The service's live OpenAPI document |
| `GET /contracts/validate-all` | Ask each consumer which provider versions it uses, then validate each one. Optional `?consumer=order-service` |

`validate-all` returns a report with an overall `compatible` flag and, per dependency, a status of `OK`, `BREAKING`, or `ERROR` (consumer or provider unreachable, or the consumer uses a version that has no recorded snapshot).

## Run it

Java 17+. First publish the provider jars to your local Maven repository (`~/.m2`):

```bash
cd product && ./mvnw clean install
cd warehouse && ./mvnw clean install
```

Then start each service in its own terminal:

```bash
cd product && ./mvnw -pl product-service spring-boot:run
cd warehouse && ./mvnw -pl warehouse-service spring-boot:run
cd order-service && ./mvnw spring-boot:run
cd contract-validator && ./mvnw spring-boot:run
```

Then try the calls in `requests.http`, or:

```bash
curl localhost:8090/contracts/product-service/validate        
curl localhost:8090/contracts/validate-all                     
curl localhost:8090/contracts/product-service/validate?version=2.0.0   
```

To see a real failure, change `inStock` from `boolean` to `String` in `product/product-api`, bump the version in `product/pom.xml` to `2.0.0`, run `./mvnw clean install` in `product/`, restart `product-service`, and validate again. `order-service` is still pinned to `1.0.0`.

## Adding another service

1. Make sure it exposes `/v3/api-docs` (for example with springdoc).
2. Save its OpenAPI YAML under `contract-validator/src/main/resources/contracts/<service>/`.
3. Add an entry under `contracts.services` in `application.yml` with its `base-url` and the snapshot `version` and `file`.
4. For a new **consumer**: add `spring-boot-starter-actuator`, publish `info.contract-dependencies.<service>=@<property>.version@` in its `application.properties`, and list it under `contracts.consumers` in `application.yml`.

No code changes needed.
