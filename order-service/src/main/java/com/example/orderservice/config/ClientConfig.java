package com.example.orderservice.config;

import com.example.product.client.ProductClient;
import com.example.warehouse.client.WarehouseClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.time.Duration;

@Configuration
public class ClientConfig {

    @Bean
    public ProductClient productClient(
            @Value("${clients.product-service.base-url}") String baseUrl,
            @Value("${clients.timeouts.connect:1s}") Duration connect,
            @Value("${clients.timeouts.read:2s}") Duration read) {
        return client(ProductClient.class, baseUrl, connect, read);
    }

    @Bean
    public WarehouseClient warehouseClient(
            @Value("${clients.warehouse-service.base-url}") String baseUrl,
            @Value("${clients.timeouts.connect:1s}") Duration connect,
            @Value("${clients.timeouts.read:2s}") Duration read) {
        return client(WarehouseClient.class, baseUrl, connect, read);
    }

    /** Builds an HTTP-interface client whose calls give up instead of hanging. */
    private static <T> T client(Class<T> type, String baseUrl, Duration connect, Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connect);
        factory.setReadTimeout(read);

        RestClient restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();

        return HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(type);
    }
}