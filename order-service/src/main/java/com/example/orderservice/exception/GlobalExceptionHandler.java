package com.example.orderservice.exception;

import com.example.orderservice.model.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;

/**
 * Turns exceptions thrown anywhere in order-service into a proper HTTP status
 * and a small JSON body, instead of a generic 500 for everything.
 *
 *  404 Not Found    - unknown product
 *  409 Conflict     - product out of stock
 *  502 Bad Gateway  - a downstream service failed, was unreachable,
 *                     or sent a response we couldn't read (e.g. a breaking contract change)
 *  500              - anything else (a bug on our side)
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(NotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(OutOfStockException.class)
    public ResponseEntity<ErrorResponse> outOfStock(OutOfStockException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponse> downstreamFailed(RestClientException e) {
        // Log the full cause: this is what on-call needs to debug a contract break
        log.error("Downstream call failed", e);
        return error(HttpStatus.BAD_GATEWAY,
                "A downstream service failed or returned an unexpected response: "
                        + e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, e.getMessage());
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        return ResponseEntity
                .status(status)
                .body(new ErrorResponse(status.value(), status.getReasonPhrase(), message));
    }
}
