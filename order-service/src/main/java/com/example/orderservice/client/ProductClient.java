package com.example.orderservice.client;

import com.example.orderservice.model.Product;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ProductClient {

    private final RestClient restClient;

    public ProductClient(
            @Value("${clients.product-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Product getProduct(String productId) {

        return restClient.get()
                .uri("/products/{productId}", productId)
                .retrieve()
                .body(Product.class);
    }
}