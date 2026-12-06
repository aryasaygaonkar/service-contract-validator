package com.example.productservice.service;

import com.example.product.api.Product;
import org.springframework.stereotype.Service;

@Service
public class ProductService {

    public Product getProduct(String productId) {

        if ("KB-100".equalsIgnoreCase(productId)) {
            return new Product(
                    "KB-100",
                    "Mechanical Keyboard",
                    "ELECTRONICS",
                    "WH-SEA",
                    true,
                    "yes");
        }

        if ("MS-200".equalsIgnoreCase(productId)) {
            return new Product(
                    "MS-200",
                    "Wireless Mouse",
                    "ELECTRONICS",
                    "WH-LON",
                    false,
                    "no"
            );
        }

        return null;
    }
}
