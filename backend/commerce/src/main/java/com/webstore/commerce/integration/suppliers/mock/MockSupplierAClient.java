package com.webstore.commerce.integration.suppliers.mock;

import com.webstore.commerce.integration.suppliers.client.SupplierClient;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "app.suppliers.mock.enabled", havingValue = "true", matchIfMissing = false)
public class MockSupplierAClient implements SupplierClient {

    private static final List<SupplierOfferResponse> OFFERS = List.of(
            // Jogos Aclamados e Multiplayer
            offer("570", 4_500L, "BRL", 12),      // Dota 2
            offer("730", 3_900L, "BRL", 0),       // Counter-Strike 2
            offer("1091500", 12_990L, "BRL", 15), // Cyberpunk 2077
            offer("1245620", 22_990L, "BRL", 8),  // Elden Ring
            offer("1086940", 19_990L, "BRL", 5),  // Baldur's Gate 3
            offer("271590", 8_990L, "BRL", 25),   // GTA V
            offer("1174180", 11_990L, "BRL", 10), // Red Dead Redemption 2
            offer("292030", 3_500L, "BRL", 30),   // The Witcher 3
            offer("582010", 4_990L, "BRL", 14),   // Monster Hunter: World
            offer("2050650", 14_990L, "BRL", 6),  // Resident Evil 4 Remake
            offer("1172470", 1_500L, "BRL", 50),  // Apex Legends
            offer("553850", 19_900L, "BRL", 20),  // Helldivers 2
            offer("2358720", 22_900L, "BRL", 18), // Black Myth: Wukong
            offer("252490", 6_500L, "BRL", 7),    // Rust
            offer("578080", 2_000L, "BRL", 0),    // PUBG

            // Indies e Simulação
            offer("105600", 1_999L, "BRL", 45),   // Terraria
            offer("413150", 2_499L, "BRL", 32),   // Stardew Valley
            offer("359550", 4_499L, "BRL", 11),   // Rainbow Six Siege
            offer("381210", 3_999L, "BRL", 9),    // Dead by Daylight
            offer("431960", 1_499L, "BRL", 100),  // Wallpaper Engine
            offer("1172620", 2_999L, "BRL", 15),  // Sea of Thieves
            offer("264710", 3_499L, "BRL", 22),   // Subnautica
            offer("1145360", 4_500L, "BRL", 18),  // Hades
            offer("1145350", 8_899L, "BRL", 30),  // Hades II
            offer("367520", 2_799L, "BRL", 25),   // Hollow Knight
            offer("504230", 1_849L, "BRL", 40),   // Celeste
            offer("427520", 7_000L, "BRL", 12),   // Factorio
            offer("294100", 6_500L, "BRL", 8),    // RimWorld
            offer("289070", 4_990L, "BRL", 14),   // Civilization VI
            offer("937010", 9_999L, "BRL", 9),    // Manor Lords

            // Moeda Dolar (USD / DOL)
            offer("550", 1_200L, "USD", 15),      // Left 4 Dead 2
            offer("620", 1_500L, "USD", 22),      // Portal 2
            offer("220", 800L, "USD", 18),       // Half-Life 2
            offer("440", 500L, "USD", 40),       // Team Fortress 2
            offer("1623730", 2_999L, "USD", 12), // Palworld
            offer("1593500", 4_999L, "USD", 8),  // God of War
            offer("2322010", 5_999L, "USD", 14), // God of War Ragnarok
            offer("1151640", 3_999L, "USD", 6),  // Horizon Zero Dawn
            offer("2420110", 5_999L, "USD", 9),  // Horizon Forbidden West
            offer("1817070", 4_999L, "USD", 11), // Marvel's Spider-Man Remastered

            // Moeda Euro (EUR)
            offer("374320", 2_999L, "EUR", 5),    // Dark Souls III
            offer("814380", 3_999L, "EUR", 7),    // Sekiro: Shadows Die Twice
            offer("1627720", 4_999L, "EUR", 13),  // Lies of P
            offer("601150", 2_499L, "EUR", 19),   // Devil May Cry 5
            offer("524220", 2_999L, "EUR", 4),    // NieR: Automata
            offer("1237970", 1_499L, "EUR", 25),  // Titanfall 2
            offer("1659040", 5_999L, "EUR", 10),  // Hitman World of Assassination
            offer("2215400", 5_999L, "EUR", 16),  // Ghost of Tsushima
            offer("2669320", 6_999L, "EUR", 20),  // EA SPORTS FC 25
            offer("1551360", 4_499L, "EUR", 17)   // Forza Horizon 5
    );

    private static SupplierOfferResponse offer(String id, Long cost, String currency, int stock) {
        return new SupplierOfferResponse(id, "STEAM", "BR", cost, currency, stock);
    }

    @Override
    public String supplierCode() {
        return "MOCK_A";
    }

    @Override
    public SupplierOfferBatch fetchOffers() {
        return SupplierOfferBatch.complete(OFFERS);
    }
}
