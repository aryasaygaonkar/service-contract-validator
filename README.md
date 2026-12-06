# Service Contract Validator

A small Spring Boot project that detects **breaking API changes** between microservices. It compares each service's live OpenAPI spec against a stored contract snapshot, and can check every dependency recorded in a registry at the version it is pinned to.

## Modules

| Module | Port | Purpose |
| --- | --- | --- |
| `order-service` | 8081 | Creates orders; calls product and warehouse services |
| `warehouse-service` | 8082 | `GET /warehouses/{warehouseId}` |
| `product-service` | 8083 | `GET /products/{productId}` |
| `contract-validator` | 8090 | Validates live contracts against snapshots |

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

Start each service in its own terminal (Java 17+):

```bash
cd product-service && ./mvnw spring-boot:run
cd warehouse-service && ./mvnw spring-boot:run
cd order-service && ./mvnw spring-boot:run
cd contract-validator && ./mvnw spring-boot:run
```

Then try the calls in `requests.http`, or:

```bash
curl localhost:8090/contracts/product-service/validate        # []
curl localhost:8090/contracts/validate-all                     # compatible: true
curl localhost:8090/contracts/product-service/validate?version=2.0.0   # reports a type change
```

To see a real failure, change `inStock` from `boolean` to `String` in `product-service`, restart it, and validate again.

## Adding another service

1. Make sure it exposes `/v3/api-docs` (for example with springdoc).
2. Save its OpenAPI YAML under `contract-validator/src/main/resources/contracts/<service>/`.
3. Add an entry under `contracts.services` in `application.yml` with its `base-url` and the snapshot `version` and `file`.
4. Optionally pin it in `dependency-registry/dependencies.yaml` so `validate-all` checks it.

No code changes needed.
