package com.webstore.commerce.integration.steam;

import com.webstore.commerce.exception.errors.ExternalApiException;
import com.webstore.commerce.integration.steam.dto.SteamAppDetailsResponse;
import com.webstore.commerce.integration.steam.dto.SteamSystemRequirements;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

@Component
public class SteamClient {
    private final RestClient client;

    public SteamClient(@Qualifier("steamRestClient") RestClient client) {
        this.client = client;
    }

    public SteamSystemRequirements getSystemRequirements(long steamAppId) {
        try {
            Map<String, SteamAppDetailsResponse> body = client.get().uri(uri -> uri.path("/api/appdetails")
                    .queryParam("appids", steamAppId).queryParam("l", "brazilian").build())
                    .retrieve().body(new ParameterizedTypeReference<>() {});
            if (body == null) return new SteamSystemRequirements(null, null);
            SteamAppDetailsResponse app = body.get(Long.toString(steamAppId));
            if (app == null || !app.success() || app.data() == null || app.data().pc_requirements() == null)
                return new SteamSystemRequirements(null, null);
            return new SteamSystemRequirements(text(app.data().pc_requirements().minimum()),
                    text(app.data().pc_requirements().recommended()));
        } catch (ResourceAccessException e) {
            throw new ExternalApiException("Unable to reach the Steam Store API", e);
        } catch (RestClientException e) {
            throw new ExternalApiException("Unexpected error while calling the Steam Store API", e);
        }
    }

    private String text(String value) {
        if (value == null) return null;
        String result = value.trim();
        return result.isEmpty() || result.equalsIgnoreCase("n/a") ? null : result;
    }
}
