package com.example.contractvalidator.model;

import java.util.List;

/**
 * Outcome of validating one consumer -> provider@version dependency.
 * status is OK, BREAKING, or ERROR (service unreachable, unknown version, ...).
 */
public record DependencyResult(
        String consumer,
        String service,
        String version,
        String status,
        List<String> breakingChanges,
        String error) {
}
