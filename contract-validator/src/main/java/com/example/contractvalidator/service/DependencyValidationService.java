package com.example.contractvalidator.service;

import com.example.contractvalidator.model.DependencyResult;
import com.example.contractvalidator.model.ValidationReport;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates every dependency recorded in the registry,
 * each at the contract version it is pinned to.
 */
@Service
public class DependencyValidationService {

    private final ContractService contractService;
    private final RegistryService registryService;

    public DependencyValidationService(
            ContractService contractService,
            RegistryService registryService) {

        this.contractService = contractService;
        this.registryService = registryService;
    }

    public ValidationReport validateAll(String consumer) {

        List<RegistryService.Dependency> dependencies =
                registryService.getDependencies(consumer);

        if (consumer != null
                && !consumer.isBlank()
                && dependencies.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No dependencies registered for consumer: "
                            + consumer);
        }

        List<DependencyResult> results = new ArrayList<>();

        for (RegistryService.Dependency dependency : dependencies) {

            try {
                List<String> breakingChanges =
                        contractService.validate(
                                dependency.service(),
                                dependency.version());

                results.add(new DependencyResult(
                        dependency.consumer(),
                        dependency.service(),
                        dependency.version(),
                        breakingChanges.isEmpty() ? "OK" : "BREAKING",
                        breakingChanges,
                        null));

            } catch (ResponseStatusException e) {

                results.add(new DependencyResult(
                        dependency.consumer(),
                        dependency.service(),
                        dependency.version(),
                        "ERROR",
                        List.of(),
                        e.getReason()));
            }
        }

        boolean compatible = results.stream()
                .allMatch(result -> "OK".equals(result.status()));

        return new ValidationReport(compatible, results);
    }
}
