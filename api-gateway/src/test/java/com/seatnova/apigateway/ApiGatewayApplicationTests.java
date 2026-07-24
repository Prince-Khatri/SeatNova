package com.seatnova.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;

import java.net.URI;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class ApiGatewayApplicationTests {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void configuresRoutesForEveryDomainService() {
        Map<String, Route> routes = routeLocator.getRoutes()
                .collectMap(Route::getId)
                .block();

        assertThat(routes)
                .isNotNull()
                .hasSize(4)
                .containsKeys(
                        "movie-service",
                        "theatre-service",
                        "booking-service",
                        "payment-service");
        assertThat(routes.get("movie-service").getUri()).isEqualTo(URI.create("lb://movie-service"));
        assertThat(routes.get("theatre-service").getUri()).isEqualTo(URI.create("lb://theatre-service"));
        assertThat(routes.get("booking-service").getUri()).isEqualTo(URI.create("lb://booking-service"));
        assertThat(routes.get("payment-service").getUri()).isEqualTo(URI.create("lb://payment-service"));
    }
}
