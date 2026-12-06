package com.example.contractvalidator.model;

import java.util.List;

public record ValidationReport(
        boolean compatible,
        List<DependencyResult> results) {
}
