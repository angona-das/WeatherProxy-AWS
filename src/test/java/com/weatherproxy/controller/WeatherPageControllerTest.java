package com.weatherproxy.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weatherproxy.service.ApiGatewayWeatherService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WeatherPageControllerTest {

    private static ThymeleafViewResolver thymeleafViewResolver() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCheckExistence(false);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        ThymeleafViewResolver viewResolver = new ThymeleafViewResolver();
        viewResolver.setTemplateEngine(engine);
        viewResolver.setCharacterEncoding("UTF-8");
        return viewResolver;
    }

    @Test
    void index_rendersWeather_whenServiceSucceeds() throws Exception {
        ApiGatewayWeatherService weatherService = new ApiGatewayWeatherService(null, new ObjectMapper(), "http://unused") {
            @Override
            public Map<String, Object> fetchWeather(String city, String units) {
                return Map.of(
                        "city", city,
                        "country", "NO",
                        "temperature", 5.5,
                        "units", units
                );
            }
        };
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WeatherPageController(weatherService))
                .setViewResolvers(thymeleafViewResolver())
                .build();

        mockMvc.perform(get("/").param("city", "Oslo").param("units", "metric"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Weather lookup")))
                .andExpect(content().string(containsString("Oslo")))
                .andExpect(content().string(containsString("NO")));
    }

    @Test
    void index_rendersError_whenServiceFails() throws Exception {
        ApiGatewayWeatherService weatherService = new ApiGatewayWeatherService(null, new ObjectMapper(), "http://unused") {
            @Override
            public Map<String, Object> fetchWeather(String city, String units) {
                throw new IllegalStateException("Upstream unavailable");
            }
        };
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WeatherPageController(weatherService))
                .setViewResolvers(thymeleafViewResolver())
                .build();

        mockMvc.perform(get("/").param("city", "Paris").param("units", "metric"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Could not load weather")))
                .andExpect(content().string(containsString("Upstream unavailable")));
    }
}
