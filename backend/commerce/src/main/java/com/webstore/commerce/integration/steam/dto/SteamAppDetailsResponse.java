package com.webstore.commerce.integration.steam.dto;

public record SteamAppDetailsResponse(boolean success, Data data) {
    public record Data(PcRequirements pc_requirements) {}
    public record PcRequirements(String minimum, String recommended) {}
}
