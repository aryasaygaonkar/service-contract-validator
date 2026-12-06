package com.example.warehouseservice.controller;

import com.example.warehouseservice.model.Warehouse;
import com.example.warehouseservice.service.WarehouseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping("/{warehouseId}")
    public ResponseEntity<Warehouse> getWarehouse(
            @PathVariable String warehouseId) {

        Warehouse warehouse = warehouseService.getWarehouse(warehouseId);

        if (warehouse == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(warehouse);
    }
}