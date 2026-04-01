package com.weatherproxy.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ProxyResponseTest {

    @Test
    void jsonRoundTrip_preservesFields() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        ProxyResponse original = new ProxyResponse(
                "SUCCESS",
                Instant.parse("2026-03-31T12:00:00Z"),
                "AWS API Gateway",
                Map.of("city", "London")
        );

        String json = mapper.writeValueAsString(original);
        ProxyResponse restored = mapper.readValue(json, ProxyResponse.class);

        assertNotNull(restored);
        assertEquals(original.status(), restored.status());
        assertEquals(original.timestamp(), restored.timestamp());
        assertEquals(original.source(), restored.source());
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) restored.data();
        assertEquals("London", data.get("city"));
    }
}
