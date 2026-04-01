package com.weatherproxy.controller;

import com.weatherproxy.service.ApiGatewayWeatherService;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class WeatherPageController {

    private final ApiGatewayWeatherService weatherService;

    public WeatherPageController(ApiGatewayWeatherService weatherService) {
        this.weatherService = weatherService;
    }

    @GetMapping("/")
    public String index(
            @RequestParam(defaultValue = "London") String city,
            @RequestParam(defaultValue = "metric") String units,
            Model model
    ) {
        model.addAttribute("city", city);
        model.addAttribute("units", units);
        try {
            Map<String, Object> weather = weatherService.fetchWeather(city.trim(), units);
            model.addAttribute("weather", weather);
            model.addAttribute("error", null);
        } catch (Exception ex) {
            model.addAttribute("weather", null);
            model.addAttribute("error", ex.getMessage());
        }
        return "index";
    }
}
