package com.weatherproxy.controller;

import com.weatherproxy.dto.ProxyResponse;
import com.weatherproxy.service.ApiGatewayWeatherService;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/weather")
public class WeatherProxyController {

    private final ApiGatewayWeatherService weatherService;

    public WeatherProxyController(ApiGatewayWeatherService weatherService) {
        this.weatherService = weatherService;
    }

    @GetMapping("/proxy")
    public ResponseEntity<ProxyResponse> proxyWeather(
            @RequestParam(defaultValue = "London") String city,
            @RequestParam(defaultValue = "metric") String units
    ) {
        try {
            Map<String, Object> externalResponse = weatherService.fetchWeather(city, units);
            ProxyResponse response = new ProxyResponse(
                    "SUCCESS",
                    Instant.now(),
                    "AWS API Gateway",
                    externalResponse
            );
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            ProxyResponse response = new ProxyResponse(
                    "ERROR",
                    Instant.now(),
                    "AWS API Gateway",
                    Map.of("message", "Could not fetch weather details", "reason", ex.getMessage())
            );
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(response);
        }
    }
}
