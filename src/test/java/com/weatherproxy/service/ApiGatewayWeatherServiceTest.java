package com.weatherproxy.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ApiGatewayWeatherServiceTest {

    private static final String BASE = "https://example.test/WeatherPOSTTest/";

    private RestClient restClient;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
    }

    @AfterEach
    void tearDown() {
        server.reset();
    }

    @Test
    void fetchWeather_postsJsonAndUnwrapsLambdaProxyBody() {
        String envelope = """
                {
                  "statusCode": 200,
                  "headers": {"Content-Type": "application/json"},
                  "body": "{\\"city\\":\\"London\\",\\"temperature\\":12.5,\\"units\\":\\"metric\\"}"
                }
                """;
        server.expect(requestTo(BASE))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"city\":\"London\",\"units\":\"metric\"}"))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        Map<String, Object> result = service.fetchWeather("London", "metric");

        assertEquals("London", result.get("city"));
        assertEquals(12.5, ((Number) result.get("temperature")).doubleValue(), 0.001);
        assertEquals("metric", result.get("units"));
        server.verify();
    }

    @Test
    void fetchWeather_throwsWhenStatusCodeNot200() {
        String envelope = "{\"statusCode\":500,\"body\":\"{}\"}";
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        assertThrows(IllegalStateException.class, () -> service.fetchWeather("X", "metric"));
    }

    @Test
    void fetchWeather_unwrapsBodyWhenBodyIsJsonObject() {
        String envelope = """
                {
                  "statusCode": 200,
                  "body": {"city":"Paris","temperature":20,"units":"metric"}
                }
                """;
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        Map<String, Object> result = service.fetchWeather("Paris", "metric");

        assertEquals("Paris", result.get("city"));
        assertEquals(20, ((Number) result.get("temperature")).intValue());
    }

    @Test
    void fetchWeather_throwsWhenEnvelopeEmpty() {
        server.expect(requestTo(BASE))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> service.fetchWeather("London", "metric")
        );
        assertTrue(ex.getMessage().contains("Empty response"));
    }

    @Test
    void fetchWeather_throwsWhenBodyStringIsInvalidJson() {
        String envelope = "{\"statusCode\":200,\"body\":\"not-json\"}";
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> service.fetchWeather("London", "metric")
        );
        assertTrue(ex.getMessage().contains("Could not parse response body JSON"));
    }

    @Test
    void fetchWeather_whenBodyIsNull_returnsEnvelopeAsMap() {
        String envelope = "{\"statusCode\":200,\"body\":null,\"upstream\":\"test\"}";
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        Map<String, Object> result = service.fetchWeather("London", "metric");

        assertEquals(200, ((Number) result.get("statusCode")).intValue());
        assertEquals("test", result.get("upstream"));
    }

    @Test
    void fetchWeather_whenBodyKeyMissing_returnsEnvelopeAsMap() {
        String envelope = "{\"statusCode\":200,\"note\":\"no-body-key\"}";
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        Map<String, Object> result = service.fetchWeather("London", "metric");

        assertEquals(200, ((Number) result.get("statusCode")).intValue());
        assertEquals("no-body-key", result.get("note"));
    }

    @Test
    void fetchWeather_whenStatusCodeIsNotANumber_stillUnwrapsStringBody() {
        String envelope = """
                {"statusCode":"200","body":"{\\"city\\":\\"Berlin\\"}"}
                """;
        server.expect(requestTo(BASE))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        ApiGatewayWeatherService service = new ApiGatewayWeatherService(restClient, new ObjectMapper(), BASE);
        Map<String, Object> result = service.fetchWeather("Berlin", "metric");

        assertEquals("Berlin", result.get("city"));
    }
}
