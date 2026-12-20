package com.example.productservice.chaos;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fault injection driven by env vars (set by scripts/faults.sh):
 *   CHAOS_LATENCY - milliseconds to sleep before handling each request
 *   CHAOS_ERRORS  - fraction of requests (0.0-1.0) to fail with 500
 * Actuator endpoints are skipped so probes and Prometheus scrapes stay healthy.
 */
@Component
public class ChaosFilter extends OncePerRequestFilter {

    private final long latencyMs = parseLong(System.getenv("CHAOS_LATENCY"));
    private final double errorRate = parseDouble(System.getenv("CHAOS_ERRORS"));

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (latencyMs > 0) {
            try {
                Thread.sleep(latencyMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (errorRate > 0 && ThreadLocalRandom.current().nextDouble() < errorRate) {
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "chaos: injected error");
            return;
        }
        chain.doFilter(request, response);
    }

    private static long parseLong(String v) {
        try { return v == null ? 0 : Long.parseLong(v.trim()); } catch (NumberFormatException e) { return 0; }
    }

    private static double parseDouble(String v) {
        try { return v == null ? 0 : Double.parseDouble(v.trim()); } catch (NumberFormatException e) { return 0; }
    }
}
