package com.example.orderservice.service;

import com.example.orderservice.client.WarehouseClient;
import com.example.orderservice.client.ProductClient;
import com.example.orderservice.model.Warehouse;
import com.example.orderservice.model.Product;
import com.example.orderservice.model.Order;
import com.example.orderservice.model.OrderRequest;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class OrderService {

    private final ProductClient productClient;
    private final WarehouseClient warehouseClient;

    public OrderService(ProductClient productClient, WarehouseClient warehouseClient) {
        this.productClient = productClient;
        this.warehouseClient = warehouseClient;
    }

    public Order createOrder(OrderRequest request) {

        Product product = productClient.getProduct(request.getProductId());

        if (product == null || !product.isInStock()) {
            throw new IllegalArgumentException(
                    "Product is out of stock"
            );
        }

        Warehouse warehouse = warehouseClient.getWarehouse(product.getWarehouseId());

        if (warehouse == null) {
            throw new IllegalArgumentException(
                    "Warehouse not found"
            );
        }

        String orderId = "ORD-" +
                UUID.randomUUID()
                        .toString()
                        .substring(0, 8);

        return new Order(
                orderId,
                product.getProductId(),
                warehouse.getWarehouseId(),
                request.getQuantity(),
                request.getPrice(),
                "CREATED"
        );
    }
}
