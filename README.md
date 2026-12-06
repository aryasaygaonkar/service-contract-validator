# Service Contract Validator

A small Spring Boot project that detects **breaking API changes** between microservices. It compares each service's live OpenAPI spec against a stored contract snapshot, and can check every dependency recorded in a registry at the version it is pinned to.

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
- `dependency-registry/dependencies.yaml` records which service depends on which contract version of which other service. It is read at startup, and the app refuses to start if it references a service or version that isn't configured.

### What counts as breaking

Compared on the 200 response of every endpoint in the snapshot:

- an endpoint (method + path) is removed
- a response field is removed
- a response field's type changes
- a new required response field is added

## Endpoints

| Endpoint | Description |
| --- | --- |
| `GET /contracts/{service}/validate` | List breaking changes for one service. Optional `?version=`, defaults to the first snapshot configured |
| `GET /contracts/{service}/current` | The service's live OpenAPI document |
| `GET /contracts/validate-all` | Validate every dependency in the registry at its pinned version. Optional `?consumer=order-service` |

`validate-all` returns a report with an overall `compatible` flag and, per dependency, a status of `OK`, `BREAKING`, or `ERROR` (service unreachable, unknown version, ...).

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
4. Optionally pin it in `dependency-registry/dependencies.yaml` so `validate-all` checks it.

No code changes needed.
