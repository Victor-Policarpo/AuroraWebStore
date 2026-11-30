package com.webstore.commerce.integration.suppliers.mock;

import com.webstore.commerce.integration.suppliers.client.SupplierClient;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "app.suppliers.mock.enabled", havingValue = "true", matchIfMissing = false)
public class MockSupplierBClient implements SupplierClient {

    private static final List<SupplierOfferResponse> OFFERS = List.of(
            // Jogos Aclamados e Multiplayer
            offer("570", 5_200L, "BRL", 3),       // Dota 2
            offer("730", 4_600L, "BRL", 8),       // Counter-Strike 2
            offer("1091500", 11_500L, "BRL", 4),  // Cyberpunk 2077 (Mais barato que o A)
            offer("1245620", 21_500L, "BRL", 12), // Elden Ring (Mais barato)
            offer("1086940", 20_500L, "BRL", 0),  // Baldur's Gate 3 (Sem estoque)
            offer("271590", 7_990L, "BRL", 40),   // GTA V
            offer("1174180", 12_500L, "BRL", 5),  // Red Dead Redemption 2
            offer("292030", 3_200L, "BRL", 18),   // The Witcher 3
            offer("582010", 5_490L, "BRL", 2),    // Monster Hunter: World
            offer("2050650", 13_990L, "BRL", 15), // Resident Evil 4 Remake
            offer("1172470", 1_200L, "BRL", 10),  // Apex Legends
            offer("553850", 18_500L, "BRL", 7),   // Helldivers 2
            offer("2358720", 21_900L, "BRL", 25), // Black Myth: Wukong
            offer("252490", 6_200L, "BRL", 0),    // Rust (Sem estoque)
            offer("578080", 1_800L, "BRL", 100),  // PUBG (Com estoque no B)

            // Indies e Simulação
            offer("105600", 1_850L, "BRL", 10),   // Terraria
            offer("413150", 2_200L, "BRL", 50),   // Stardew Valley
            offer("359550", 4_990L, "BRL", 3),    // Rainbow Six Siege
            offer("381210", 3_500L, "BRL", 20),   // Dead by Daylight
            offer("431960", 1_699L, "BRL", 15),   // Wallpaper Engine
            offer("1172620", 2_799L, "BRL", 8),   // Sea of Thieves
            offer("264710", 3_199L, "BRL", 14),   // Subnautica
            offer("1145360", 4_100L, "BRL", 5),   // Hades
            offer("1145350", 8_299L, "BRL", 12),  // Hades II
            offer("367520", 2_499L, "BRL", 10),   // Hollow Knight
            offer("504230", 1_699L, "BRL", 18),   // Celeste
            offer("427520", 6_500L, "BRL", 25),   // Factorio
            offer("294100", 5_990L, "BRL", 30),   // RimWorld
            offer("289070", 4_500L, "BRL", 9),    // Civilization VI
            offer("937010", 9_499L, "BRL", 16),   // Manor Lords

            // Moeda Dolar (USD / DOL)
            offer("550", 999L, "USD", 50),       // Left 4 Dead 2
            offer("620", 1_299L, "USD", 14),      // Portal 2
            offer("220", 699L, "USD", 30),       // Half-Life 2
            offer("440", 450L, "USD", 80),       // Team Fortress 2
            offer("1623730", 2_799L, "USD", 5),  // Palworld
            offer("1593500", 4_500L, "USD", 18), // God of War
            offer("2322010", 5_499L, "USD", 2),   // God of War Ragnarok
            offer("1151640", 3_499L, "USD", 12), // Horizon Zero Dawn
            offer("2420110", 5_500L, "USD", 20), // Horizon Forbidden West
            offer("1817070", 4_499L, "USD", 3),  // Marvel's Spider-Man Remastered

            // Moeda Euro (EUR)
            offer("374320", 2_799L, "EUR", 10),   // Dark Souls III
            offer("814380", 3_500L, "EUR", 2),    // Sekiro: Shadows Die Twice
            offer("1627720", 4_500L, "EUR", 8),   // Lies of P
            offer("601150", 2_199L, "EUR", 15),  // Devil May Cry 5
            offer("524220", 2_799L, "EUR", 11),  // NieR: Automata
            offer("1237970", 1_299L, "EUR", 40),  // Titanfall 2
            offer("1659040", 5_499L, "EUR", 7),   // Hitman World of Assassination
            offer("2215400", 5_500L, "EUR", 9),   // Ghost of Tsushima
            offer("2669320", 6_499L, "EUR", 13),  // EA SPORTS FC 25
            offer("1551360", 4_199L, "EUR", 22)
    );

    private static SupplierOfferResponse offer(String id, Long cost, String currency, int stock) {
        return new SupplierOfferResponse(id, "STEAM", "BR", cost, currency, stock);
    }

    @Override
    public String supplierCode() {
        return "MOCK_B";
    }

    @Override
    public SupplierOfferBatch fetchOffers() {
        return SupplierOfferBatch.complete(OFFERS);
    }
}
