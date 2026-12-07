package com.example.product.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response body of GET /products/{productId}.
 * Changing a field here is a contract change: bump the version in product/pom.xml.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Product {

    private String productId;
    private String name;
    private String category;
    private String warehouseId;
    private boolean inStock;
    private String inStockString;
}
