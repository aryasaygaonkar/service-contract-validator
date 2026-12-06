package com.example.orderservice.model;

/** The JSON body returned for every error, e.g. {"status":404,"error":"Not Found","message":"..."}. */
public record ErrorResponse(int status, String error, String message) {
}
