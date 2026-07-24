package com.seatnova.apigateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRouteConfig {

    @Bean
    RouteLocator serviceRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("movie-service", route -> route
                        .path("/api/movie-service/**")
                        .filters(filters -> filters.stripPrefix(2))
                        .uri("lb://movie-service"))
                .route("theatre-service", route -> route
                        .path("/api/theatre-service/**")
                        .filters(filters -> filters.stripPrefix(2))
                        .uri("lb://theatre-service"))
                .route("booking-service", route -> route
                        .path("/api/booking-service/**")
                        .filters(filters -> filters.stripPrefix(2))
                        .uri("lb://booking-service"))
                .route("payment-service", route -> route
                        .path("/api/payment-service/**")
                        .filters(filters -> filters.stripPrefix(2))
                        .uri("lb://payment-service"))
                .build();
    }
}
