package com.webstore.commerce.integration.steam;

import com.webstore.commerce.exception.errors.ExternalApiException;
import com.webstore.commerce.integration.steam.dto.SteamSystemRequirements;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SteamClientTest {
    private MockRestServiceServer server;
    private SteamClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://store.steampowered.com");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new SteamClient(builder.build());
    }

    @Test
    void readsBothRequirementsFromAppDetailsResponse() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withSuccess("""
                        {"730":{"success":true,"data":{"pc_requirements":{
                          "minimum":"<p>Minimum</p>","recommended":"Recommended"}}}}
                        """, MediaType.APPLICATION_JSON));
        assertEquals(new SteamSystemRequirements("<p>Minimum</p>", "Recommended"),
                client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void handlesFalseSuccessAndMissingRequirementFields() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withSuccess("{\"730\":{\"success\":true,\"data\":{\"pc_requirements\":{\"minimum\":\" \"}}}}",
                        MediaType.APPLICATION_JSON));
        assertEquals(new SteamSystemRequirements(null, null), client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void ignoresAppDetailsWhenSteamReportsSuccessFalse() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withSuccess("{\"730\":{\"success\":false}}", MediaType.APPLICATION_JSON));
        assertEquals(new SteamSystemRequirements(null, null), client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void reportsHttpFailuresToCaller() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withServerError());
        assertThrows(ExternalApiException.class, () -> client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void reportsRateLimit429ToCallerAsExternalApiException() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(ExternalApiException.class, () -> client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void reports4xxClientErrorToCallerAsExternalApiException() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withBadRequest());
        assertThrows(ExternalApiException.class, () -> client.getSystemRequirements(730));
        server.verify();
    }

    @Test
    void reportsMalformedJsonToCallerAsExternalApiException() {
        server.expect(requestTo("https://store.steampowered.com/api/appdetails?appids=730&l=brazilian"))
                .andRespond(withSuccess("{not-valid-json", MediaType.APPLICATION_JSON));
        assertThrows(ExternalApiException.class, () -> client.getSystemRequirements(730));
        server.verify();
    }
}
