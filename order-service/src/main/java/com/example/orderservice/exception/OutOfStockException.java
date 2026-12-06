package com.example.orderservice.exception;

/** The product exists but can't be ordered right now → 409 Conflict. */
public class OutOfStockException extends RuntimeException {

    public OutOfStockException(String message) {
        super(message);
    }
}
