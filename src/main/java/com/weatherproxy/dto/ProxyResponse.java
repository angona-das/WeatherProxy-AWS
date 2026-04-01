package com.weatherproxy.dto;

import java.time.Instant;

public record ProxyResponse(
        String status,
        Instant timestamp,
        String source,
        Object data
) {
}
