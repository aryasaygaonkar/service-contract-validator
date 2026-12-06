package com.example.product.client;

import com.example.product.api.Product;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * HTTP interface for product-service. You only declare the endpoint;
 * Spring generates the class that makes the HTTP call.
 */
public interface ProductClient {

    @GetExchange("/products/{productId}")
    Product getProduct(@PathVariable("productId") String productId);

    /** Builds a client pointing at a running product-service, e.g. http://localhost:8083. */
    static ProductClient create(String baseUrl) {
        RestClient restClient = RestClient.builder().baseUrl(baseUrl).build();
        return HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(ProductClient.class);
    }
}
