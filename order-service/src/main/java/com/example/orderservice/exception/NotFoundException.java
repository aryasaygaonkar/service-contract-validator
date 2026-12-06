package com.example.orderservice.exception;

/** The caller asked for something that doesn't exist (e.g. an unknown productId) → 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
