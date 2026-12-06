package com.example.contractvalidator.service;

import com.example.contractvalidator.model.DependencyResult;
import com.example.contractvalidator.model.ValidationReport;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates every dependency each consumer reports for itself,
 * each at the contract version that consumer was built against.
 */
@Service
public class DependencyValidationService {

    private final ContractService contractService;
    private final DependencyDiscoveryService discoveryService;

    public DependencyValidationService(
            ContractService contractService,
            DependencyDiscoveryService discoveryService) {

        this.contractService = contractService;
        this.discoveryService = discoveryService;
    }

    public ValidationReport validateAll(String consumer) {

        List<DependencyResult> results = new ArrayList<>();

        for (DependencyDiscoveryService.Discovery discovery :
                discoveryService.discover(consumer)) {

            // Consumer unreachable or not publishing its versions:
            // we cannot prove it is safe, so it is not OK.
            if (discovery.error() != null) {
                results.add(new DependencyResult(
                        discovery.consumer(), null, null,
                        "ERROR", List.of(), discovery.error()));
                continue;
            }

            for (DependencyDiscoveryService.Dependency dependency :
                    discovery.dependencies()) {

                results.add(validate(dependency));
            }
        }

        boolean compatible = results.stream()
                .allMatch(result -> "OK".equals(result.status()));

        return new ValidationReport(compatible, results);
    }

    private DependencyResult validate(
            DependencyDiscoveryService.Dependency dependency) {

        try {
            List<String> breakingChanges =
                    contractService.validate(
                            dependency.service(),
                            dependency.version());

            return new DependencyResult(
                    dependency.consumer(),
                    dependency.service(),
                    dependency.version(),
                    breakingChanges.isEmpty() ? "OK" : "BREAKING",
                    breakingChanges,
                    null);

        } catch (ResponseStatusException e) {

            // e.g. the consumer uses a version with no recorded snapshot
            return new DependencyResult(
                    dependency.consumer(),
                    dependency.service(),
                    dependency.version(),
                    "ERROR",
                    List.of(),
                    e.getReason());
        }
    }
}
