package com.example.contractvalidator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Binds the "contracts" section of application.yml:
 * which services can be validated, where their live OpenAPI
 * document lives, and which contract snapshots exist for them.
 */
@Component
@ConfigurationProperties(prefix = "contracts")
public class ContractsProperties {

    /** Classpath location of the dependency registry file. */
    private String registry;

    /** Validatable services, keyed by service name. */
    private Map<String, ServiceConfig> services = new LinkedHashMap<>();

    public String getRegistry() {
        return registry;
    }

    public void setRegistry(String registry) {
        this.registry = registry;
    }

    public Map<String, ServiceConfig> getServices() {
        return services;
    }

    public void setServices(Map<String, ServiceConfig> services) {
        this.services = services;
    }

    public static class ServiceConfig {

        private String baseUrl;
        private String apiDocsPath = "/v3/api-docs";
        private List<Snapshot> snapshots = new ArrayList<>();

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiDocsPath() {
            return apiDocsPath;
        }

        public void setApiDocsPath(String apiDocsPath) {
            this.apiDocsPath = apiDocsPath;
        }

        public List<Snapshot> getSnapshots() {
            return snapshots;
        }

        public void setSnapshots(List<Snapshot> snapshots) {
            this.snapshots = snapshots;
        }
    }

    public static class Snapshot {

        private String version;
        private String file;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getFile() {
            return file;
        }

        public void setFile(String file) {
            this.file = file;
        }
    }
}
