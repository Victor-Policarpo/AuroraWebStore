package com.webstore.commerce.integration.steam;

import com.webstore.commerce.exception.errors.ExternalApiException;
import com.webstore.commerce.integration.steam.dto.SteamSystemRequirements;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SteamServiceTest {

    @Mock
    private SteamClient steamClient;

    private SteamService steamService;

    @BeforeEach
    void setUp() {
        steamService = new SteamService(steamClient);
    }

    @Test
    void delegatesToSteamClientAndReturnsRequirements() {
        SteamSystemRequirements expected = new SteamSystemRequirements("Min specs", "Rec specs");
        when(steamClient.getSystemRequirements(730L)).thenReturn(expected);

        SteamSystemRequirements result = steamService.getSystemRequirements(730L);

        assertEquals(expected, result);
        verify(steamClient).getSystemRequirements(730L);
    }

    @Test
    void returnsEmptyRequirementsWithoutCallingClientWhenSteamAppIdIsNull() {
        SteamSystemRequirements result = steamService.getSystemRequirements(null);

        assertEquals(new SteamSystemRequirements(null, null), result);
        verifyNoInteractions(steamClient);
    }

    @Test
    void returnsEmptyRequirementsWhenClientReturnsEmptyRequirements() {
        SteamSystemRequirements empty = new SteamSystemRequirements(null, null);
        when(steamClient.getSystemRequirements(730L)).thenReturn(empty);

        SteamSystemRequirements result = steamService.getSystemRequirements(730L);

        assertEquals(empty, result);
        verify(steamClient).getSystemRequirements(730L);
    }

    @Test
    void propagatesExternalApiExceptionFromClient() {
        when(steamClient.getSystemRequirements(730L))
                .thenThrow(new ExternalApiException("Steam Store API unavailable"));

        assertThrows(ExternalApiException.class, () -> steamService.getSystemRequirements(730L));
        verify(steamClient).getSystemRequirements(730L);
    }
}
