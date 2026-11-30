package com.webstore.commerce.integration.steam;

import com.webstore.commerce.integration.steam.dto.SteamSystemRequirements;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SteamService {
    private final SteamClient client;

    public SteamSystemRequirements getSystemRequirements(Long steamAppId) {
        if (steamAppId == null) return new SteamSystemRequirements(null, null);
        return client.getSystemRequirements(steamAppId);
    }
}
