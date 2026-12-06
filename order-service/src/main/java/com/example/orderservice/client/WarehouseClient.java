package com.example.orderservice.client;

import com.example.orderservice.model.Warehouse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WarehouseClient {

    private final RestClient restClient;

    public WarehouseClient(
            @Value("${clients.warehouse-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Warehouse getWarehouse(String warehouseId) {

        return restClient.get()
                .uri("/warehouses/{warehouseId}", warehouseId)
                .retrieve()
                .body(Warehouse.class);
    }
}