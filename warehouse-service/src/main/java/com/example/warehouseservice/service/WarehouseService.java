package com.example.warehouseservice.service;

import com.example.warehouseservice.model.Warehouse;
import org.springframework.stereotype.Service;

@Service
public class WarehouseService {

    public Warehouse getWarehouse(String warehouseId) {

        if ("WH-SEA".equalsIgnoreCase(warehouseId)) {
            return new Warehouse(
                    "WH-SEA",
                    "Seattle Fulfillment Center",
                    "US",
                    "USD"
            );
        }

        if ("WH-LON".equalsIgnoreCase(warehouseId)) {
            return new Warehouse(
                    "WH-LON",
                    "London Distribution Hub",
                    "UK",
                    "GBP"
            );
        }

        return null;
    }
}
