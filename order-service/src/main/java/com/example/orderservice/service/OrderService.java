package com.example.orderservice.service;

import com.example.warehouse.client.WarehouseClient;
import com.example.product.client.ProductClient;
import com.example.warehouse.api.Warehouse;
import com.example.product.api.Product;
import com.example.orderservice.exception.NotFoundException;
import com.example.orderservice.exception.OutOfStockException;
import com.example.orderservice.model.Order;
import com.example.orderservice.model.OrderRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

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

        Product product = fetchProduct(request.getProductId());

        if (!"yes".equalsIgnoreCase(product.getInStockString())) {
            throw new OutOfStockException(
                    "Product " + product.getProductId() + " is out of stock");
        }

        Warehouse warehouse = fetchWarehouse(product);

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

    /** 404 from product-service means the caller sent an unknown productId. */
    private Product fetchProduct(String productId) {

        try {
            Product product = productClient.getProduct(productId);

            if (product == null) {
                throw new NotFoundException("Product " + productId + " not found");
            }

            return product;

        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException("Product " + productId + " not found");
        }
    }

    /**
     * A product pointing at a warehouse that doesn't exist is bad data on our side,
     * not the caller's fault, so it is NOT reported as 404 to the caller.
     */
    private Warehouse fetchWarehouse(Product product) {

        try {
            Warehouse warehouse = warehouseClient.getWarehouse(product.getWarehouseId());

            if (warehouse == null) {
                throw new IllegalStateException("Warehouse " + product.getWarehouseId()
                        + " of product " + product.getProductId() + " not found");
            }

            return warehouse;

        } catch (HttpClientErrorException.NotFound e) {
            throw new IllegalStateException("Warehouse " + product.getWarehouseId()
                    + " of product " + product.getProductId() + " not found");
        }
    }
}
