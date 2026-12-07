package com.example.orderservice.config;

import com.example.product.client.ProductClient;
import com.example.warehouse.client.WarehouseClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * order-service no longer writes its own HTTP code or models:
 * it uses the client jars published by the product and warehouse teams.
 * Only the base URLs are its own configuration.
 */
@Configuration
public class ClientConfig {

    @Bean
    public ProductClient productClient(
            @Value("${clients.product-service.base-url}") String baseUrl) {
        return ProductClient.create(baseUrl);
    }

    @Bean
    public WarehouseClient warehouseClient(
            @Value("${clients.warehouse-service.base-url}") String baseUrl) {
        return WarehouseClient.create(baseUrl);
    }
}
