package com.lunatech.toggl.mcp;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@ApplicationScoped
public class TogglAuthFilter implements ClientRequestFilter {

    @ConfigProperty(name = "toggl.api-token", defaultValue = "")
    String apiToken;

    @Override
    public void filter(ClientRequestContext requestContext) {
        String credentials = apiToken.strip() + ":api_token";
        String header = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        requestContext.getHeaders().putSingle("Authorization", header);
    }
}
