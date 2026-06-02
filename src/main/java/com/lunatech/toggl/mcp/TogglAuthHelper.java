package com.lunatech.toggl.mcp;

import org.eclipse.microprofile.config.ConfigProvider;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class TogglAuthHelper {

    public static String basicAuthHeader() {
        String token = ConfigProvider.getConfig()
                .getOptionalValue("toggl.api-token", String.class)
                .orElse("");
        String raw = token.strip() + ":api_token";
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
