package com.example.warehouse.client;

import com.example.warehouse.api.Warehouse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * HTTP interface for warehouse-service. You only declare the endpoint;
 * Spring generates the class that makes the HTTP call.
 */
public interface WarehouseClient {

    @GetExchange("/warehouses/{warehouseId}")
    Warehouse getWarehouse(@PathVariable("warehouseId") String warehouseId);

    /** Builds a client pointing at a running warehouse-service, e.g. http://localhost:8083. */
    static WarehouseClient create(String baseUrl) {
        RestClient restClient = RestClient.builder().baseUrl(baseUrl).build();
        return HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(WarehouseClient.class);
    }
}
