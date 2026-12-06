package com.example.contractvalidator.controller;

import com.example.contractvalidator.model.ValidationReport;
import com.example.contractvalidator.service.ContractService;
import com.example.contractvalidator.service.DependencyValidationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/contracts")
public class ContractController {

    private final ContractService contractService;
    private final DependencyValidationService dependencyValidationService;

    public ContractController(
            ContractService contractService,
            DependencyValidationService dependencyValidationService) {

        this.contractService = contractService;
        this.dependencyValidationService = dependencyValidationService;
    }

    // Compare one service's live contract with a stored snapshot.
    // "version" is optional and defaults to the first snapshot configured.
    @GetMapping("/{service}/validate")
    public List<String> validate(
            @PathVariable("service") String service,
            @RequestParam(name = "version", required = false)
            String version) {

        return contractService.validate(service, version);
    }

    @GetMapping("/{service}/current")
    public Map<String, Object> getCurrentContract(
            @PathVariable("service") String service) {

        return contractService.loadCurrentContract(service);
    }

    // Validate every dependency in the registry at its pinned version.
    // Optionally limit to one consumer, e.g. ?consumer=order-service
    @GetMapping("/validate-all")
    public ValidationReport validateAll(
            @RequestParam(name = "consumer", required = false)
            String consumer) {

        return dependencyValidationService.validateAll(consumer);
    }
}
