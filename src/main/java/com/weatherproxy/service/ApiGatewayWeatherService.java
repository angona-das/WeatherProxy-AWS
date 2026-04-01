package com.weatherproxy.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class ApiGatewayWeatherService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String weatherApiGatewayUrl;

    public ApiGatewayWeatherService(
            RestClient restClient,
            ObjectMapper objectMapper,
            @Value("${weather.api-gateway-url}") String weatherApiGatewayUrl
    ) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.weatherApiGatewayUrl = weatherApiGatewayUrl;
    }

    /**
     * Calls the AWS API Gateway POST endpoint and returns the inner weather payload.
     * The upstream returns a Lambda proxy envelope: {@code { "statusCode", "headers", "body" }}
     * where {@code body} is a JSON string containing the weather object.
     */
    public Map<String, Object> fetchWeather(String city, String units) {
        Map<String, Object> requestBody = Map.of("city", city, "units", units);

        @SuppressWarnings("unchecked")
        Map<String, Object> envelope = restClient.post()
                .uri(weatherApiGatewayUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(Map.class);

        return unwrapEnvelope(envelope);
    }

    private Map<String, Object> unwrapEnvelope(Map<String, Object> envelope) {
        if (envelope == null || envelope.isEmpty()) {
            throw new IllegalStateException("Empty response from weather API");
        }

        Object statusCodeObj = envelope.get("statusCode");
        if (statusCodeObj instanceof Number statusNum && statusNum.intValue() != 200) {
            throw new IllegalStateException("Upstream returned statusCode: " + statusNum);
        }

        Object body = envelope.get("body");
        if (body instanceof String bodyJson) {
            try {
                return new LinkedHashMap<>(objectMapper.readValue(bodyJson, MAP_TYPE));
            } catch (Exception ex) {
                throw new IllegalStateException("Could not parse response body JSON: " + ex.getMessage(), ex);
            }
        }
        if (body instanceof Map<?, ?> bodyMap) {
            Map<String, Object> out = new LinkedHashMap<>();
            bodyMap.forEach((k, v) -> out.put(String.valueOf(k), v));
            return out;
        }

        return Collections.unmodifiableMap(new LinkedHashMap<>(envelope));
    }
}
