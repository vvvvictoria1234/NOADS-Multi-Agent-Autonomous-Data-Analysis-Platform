package com.noads.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Strongly-typed view of the `noads.*` block in application.yml.
 *
 * Spring Boot binds this once at startup; downstream services inject it via
 * constructor rather than chasing @Value strings around. Default values here
 * intentionally mirror the YAML so a missing key still boots the app.
 */
@Configuration
@ConfigurationProperties(prefix = "noads")
public class NoadsProperties {

    private Storage storage = new Storage();
    private Python python = new Python();
    private Hil hil = new Hil();
    private Security security = new Security();

    public Storage getStorage() { return storage; }
    public void setStorage(Storage storage) { this.storage = storage; }
    public Python getPython() { return python; }
    public void setPython(Python python) { this.python = python; }
    public Hil getHil() { return hil; }
    public void setHil(Hil hil) { this.hil = hil; }
    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }

    public static class Storage {
        private String root = "./storage";
        private String datasetsSubdir = "datasets";
        private String sessionsSubdir = "sessions";

        public String getRoot() { return root; }
        public void setRoot(String root) { this.root = root; }
        public String getDatasetsSubdir() { return datasetsSubdir; }
        public void setDatasetsSubdir(String datasetsSubdir) { this.datasetsSubdir = datasetsSubdir; }
        public String getSessionsSubdir() { return sessionsSubdir; }
        public void setSessionsSubdir(String sessionsSubdir) { this.sessionsSubdir = sessionsSubdir; }
    }

    public static class Python {
        private String baseUrl = "http://127.0.0.1:8001";
        private int timeoutSeconds = 30;

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }

    public static class Hil {
        private int timeoutSeconds = 0;

        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }

    public static class Security {
        private Jwt jwt = new Jwt();
        private boolean singleUser = true;
        private String defaultUsername = "default";

        public Jwt getJwt() { return jwt; }
        public void setJwt(Jwt jwt) { this.jwt = jwt; }
        public boolean isSingleUser() { return singleUser; }
        public void setSingleUser(boolean singleUser) { this.singleUser = singleUser; }
        public String getDefaultUsername() { return defaultUsername; }
        public void setDefaultUsername(String defaultUsername) { this.defaultUsername = defaultUsername; }

        public static class Jwt {
            private String secret = "noads-dev-secret-please-change-in-production-environment-32";
            private String issuer = "noads";
            private long ttlMinutes = 720;

            public String getSecret() { return secret; }
            public void setSecret(String secret) { this.secret = secret; }
            public String getIssuer() { return issuer; }
            public void setIssuer(String issuer) { this.issuer = issuer; }
            public long getTtlMinutes() { return ttlMinutes; }
            public void setTtlMinutes(long ttlMinutes) { this.ttlMinutes = ttlMinutes; }
        }
    }
}
