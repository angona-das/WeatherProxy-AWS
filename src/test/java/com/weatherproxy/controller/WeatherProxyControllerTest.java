package com.weatherproxy.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weatherproxy.service.ApiGatewayWeatherService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WeatherProxyControllerTest {

    @Test
    void proxyWeather_returnsSuccessResponse_whenUpstreamCallSucceeds() throws Exception {
        Map<String, Object> upstreamPayload = Map.of(
                "city", "London",
                "temperature", 15.4,
                "units", "metric"
        );
        ApiGatewayWeatherService weatherService = new ApiGatewayWeatherService(null, new ObjectMapper(), "http://unused") {
            @Override
            public Map<String, Object> fetchWeather(String city, String units) {
                return upstreamPayload;
            }
        };
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WeatherProxyController(weatherService)).build();

        mockMvc.perform(get("/api/weather/proxy")
                        .queryParam("city", "London")
                        .queryParam("units", "metric")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.source").value("AWS API Gateway"))
                .andExpect(jsonPath("$.data.city").value("London"))
                .andExpect(jsonPath("$.data.units").value("metric"));
    }

    @Test
    void proxyWeather_returnsBadGateway_whenUpstreamCallFails() throws Exception {
        ApiGatewayWeatherService weatherService = new ApiGatewayWeatherService(null, new ObjectMapper(), "http://unused") {
            @Override
            public Map<String, Object> fetchWeather(String city, String units) {
                throw new RuntimeException("Upstream timeout");
            }
        };
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WeatherProxyController(weatherService)).build();

        mockMvc.perform(get("/api/weather/proxy")
                        .queryParam("city", "Paris")
                        .queryParam("units", "metric")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.source").value("AWS API Gateway"))
                .andExpect(jsonPath("$.data.message").value("Could not fetch weather details"))
                .andExpect(jsonPath("$.data.reason").value("Upstream timeout"));
    }
}
