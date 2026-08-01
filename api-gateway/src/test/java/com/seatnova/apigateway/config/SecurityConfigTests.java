package com.seatnova.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class SecurityConfigTests {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void configuresExplicitCredentialedCorsOrigins() {
        CorsConfigurationSource source = securityConfig.corsConfigurationSource(
                List.of("https://app.seatnova.example"));
        CorsConfiguration configuration = source.getCorsConfiguration(
                MockServerWebExchange.from(MockServerHttpRequest.get("/api/movie-service/movies")));

        assertThat(configuration).isNotNull();
        assertThat(configuration.getAllowedOrigins())
                .containsExactly("https://app.seatnova.example");
        assertThat(configuration.getAllowedMethods()).contains("GET", "POST", "OPTIONS");
        assertThat(configuration.getAllowedHeaders())
                .contains("Authorization", "Content-Type");
        assertThat(configuration.getAllowCredentials()).isTrue();
    }

    @Test
    void rejectsWildcardOriginsWhenCredentialsAreEnabled() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> securityConfig.corsConfigurationSource(List.of("*")))
                .withMessageContaining("explicit origins");
    }
}
