package com.example.warehouse.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response body of GET /warehouses/{warehouseId}.
 * Changing a field here is a contract change: bump the version in warehouse/pom.xml.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Warehouse {

    private String warehouseId;
    private String name;
    private String country;
    private String currency;
}
