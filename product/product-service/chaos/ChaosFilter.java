package com.example.productservice.chaos;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Fault injector for experiments. Controlled by env vars:
 *   CHAOS_LATENCY = extra delay in ms before answering (0 = off)
 *   CHAOS_ERRORS  = fraction of requests that fail with 500 (0.0 - 1.0)
 * Only affects /products/** so health checks and metrics stay normal.
 */
@Component
public class ChaosFilter extends OncePerRequestFilter {

    private final long latencyMs;
    private final double errorRate;

    public ChaosFilter(@Value("${chaos.latency:0}") long latencyMs,
                       @Value("${chaos.errors:0}") double errorRate) {
        this.latencyMs = latencyMs;
        this.errorRate = errorRate;
        if (latencyMs > 0 || errorRate > 0) {
            logger.warn("CHAOS ENABLED: latency=" + latencyMs + "ms, errorRate=" + errorRate);
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/products");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (latencyMs > 0) {
            try {
                Thread.sleep(latencyMs);
            } catch (InterruptedException e) {