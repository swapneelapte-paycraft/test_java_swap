package com.paycraftsol.TA;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ta")
public record TaProperties(
        String baseUrl,
        String userId,
        String secretKey,
        String tokenEndpoint,
        String trustStore,
        String trustStorePassword,
        int tokenValidityMinutes,
        boolean isTokenExpire
) {}
