package com.axiom.identity;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("axiom.auth")
record AuthProperties(String publicUrl, Duration sessionAbsoluteTimeout, Throttle throttle, Google google) {

    record Throttle(int maxAttemptsPerAccount, int maxAttemptsPerIp, Duration window) {
    }

    record Google(String clientId, String clientSecret, String issuerUri, String authorizationUri, String tokenUri,
            String jwkSetUri) {

        boolean enabled() {
            return !clientId.isBlank() && !clientSecret.isBlank();
        }

        @Override
        public String toString() {
            return "Google[enabled=" + enabled() + "]";
        }
    }

    boolean secureCookies() {
        return publicUrl.startsWith("https://");
    }
}
