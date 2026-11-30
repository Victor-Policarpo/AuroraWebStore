package com.webstore.commerce.migration;

import com.webstore.commerce.support.AbstractPostgresIntegrationTest;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the V9 -> V10 -> V11 upgrade path against a real PostgreSQL database.
 *
 * <p>Docker is not available in every developer/CI environment, so the base
 * class disables this test automatically when no daemon is present.</p>
 */
class SupplierOfferMigrationIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final UUID LEGACY_SUPPLIER_ID = UUID.randomUUID();
    private static final UUID LEGACY_PRODUCT_ID = UUID.randomUUID();
    private static final UUID LEGACY_OFFER_ID = UUID.randomUUID();

    @Test
    void upgradesLegacySupplierOffersAndBootstrapsPricingRules() throws Exception {
        migrateTo("9");
        insertLegacySupplierAndProduct();
        migrateTo("10");
        insertLegacyOfferWithoutPlatformOrRegion();
        migrateToLatest();

        try (Connection connection = openConnection()) {
            assertOfferWasBackfilledAndCanonicalized(connection);
            assertPlatformAndRegionAreMandatory(connection);
            assertMockSuppliersAreIdempotent(connection);
            assertPricingSettingsWereBootstrapped(connection);
            assertOptimisticLockingColumnsExist(connection);
            assertCompositeIdentityConstraintIsEnforced(connection);
        }
    }

    private void migrateTo(String version) {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion(version))
                .load()
                .migrate();
    }

    private void migrateToLatest() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void insertLegacySupplierAndProduct() throws SQLException {
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO suppliers (id, name, code, active, created_at, updated_at)
                    VALUES ('%s', 'Mock Supplier A', 'LEGACY', TRUE, NOW(), NOW())
                    """.formatted(LEGACY_SUPPLIER_ID));
            statement.executeUpdate("""
                    INSERT INTO products (id, name, slug, description, brand, platform, region, base_price,
                                          base_currency, status, igdb_id, product_type_id, created_at, updated_at)
                    VALUES ('%s', 'Legacy Game', 'legacy-game', 'Legacy description', 'Legacy Studio',
                            ' pc ', ' br ', 10000, 'BRL', 'ACTIVE', 999001,
                            '00000000-0000-0000-0000-000000000001', NOW(), NOW())
                    """.formatted(LEGACY_PRODUCT_ID));
        }
    }

    private void insertLegacyOfferWithoutPlatformOrRegion() throws SQLException {
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO supplier_offers (id, product_id, supplier_id, wholesale_price, wholesale_currency,
                                                 stock_quantity, active, created_at, updated_at)
                    VALUES ('%s', '%s', '%s', 9000, 'BRL', 5, TRUE, NOW(), NOW())
                    """.formatted(LEGACY_OFFER_ID, LEGACY_PRODUCT_ID, LEGACY_SUPPLIER_ID));
        }
    }

    private void assertOfferWasBackfilledAndCanonicalized(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT platform, region FROM supplier_offers WHERE id = '%s'
                     """.formatted(LEGACY_OFFER_ID))) {
            assertTrue(result.next(), "The legacy offer must survive the migration");
            assertEquals("STEAM", result.getString("platform"));
            assertEquals("BR", result.getString("region"));
        }
    }

    private void assertPlatformAndRegionAreMandatory(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT column_name, is_nullable
                     FROM information_schema.columns
                     WHERE table_name = 'supplier_offers'
                       AND column_name IN ('platform', 'region')
                     """)) {
            int columns = 0;
            while (result.next()) {
                columns++;
                assertEquals("NO", result.getString("is_nullable"),
                        result.getString("column_name") + " must be NOT NULL");
            }
            assertEquals(2, columns);
        }
    }

    private void assertMockSuppliersAreIdempotent(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT name FROM suppliers WHERE code = 'MOCK_A'
                     """)) {
            assertTrue(result.next(), "MOCK_A must exist after V11");
            assertEquals("Mock Supplier A (MOCK_A)", result.getString("name"),
                    "The seed must not reuse a name owned by a different supplier code");
            assertFalse(result.next(), "The mock seed must be idempotent");
        }
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT COUNT(*) FROM suppliers WHERE code IN ('MOCK_A', 'MOCK_B')
                     """)) {
            assertTrue(result.next());
            assertEquals(2, result.getInt(1));
        }
    }

    private void assertPricingSettingsWereBootstrapped(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT margin FROM pricing_settings WHERE id = 1
                     """)) {
            assertTrue(result.next(), "The global pricing settings row must exist");
            BigDecimal margin = result.getBigDecimal("margin");
            assertNotNull(margin);
            assertEquals(0, new BigDecimal("0.10000000").compareTo(margin));
        }
    }

    private void assertOptimisticLockingColumnsExist(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT table_name FROM information_schema.columns
                     WHERE column_name = 'version'
                       AND table_name IN ('products', 'supplier_offers', 'pricing_settings')
                     """)) {
            int tables = 0;
            while (result.next()) {
                tables++;
            }
            assertEquals(3, tables, "Every concurrently mutated table needs a version column");
        }
    }

    private void assertCompositeIdentityConstraintIsEnforced(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT COUNT(*) FROM pg_constraint
                     WHERE conname = 'uq_supplier_offers_identity'
                       AND conrelid = 'supplier_offers'::regclass
                     """)) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }

        try (Connection duplicate = openConnection(); Statement statement = duplicate.createStatement()) {
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO supplier_offers (id, product_id, supplier_id, wholesale_price, wholesale_currency,
                                                 stock_quantity, active, platform, region, created_at, updated_at,
                                                 version)
                    VALUES ('%s', '%s', '%s', 9500, 'BRL', 5, TRUE, 'STEAM', 'BR', NOW(), NOW(), 0)
                    """.formatted(UUID.randomUUID(), LEGACY_PRODUCT_ID, LEGACY_SUPPLIER_ID)),
                    "The same product/supplier/platform/region/currency must be unique");
        }

        try (Connection invalid = openConnection(); Statement statement = invalid.createStatement()) {
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO supplier_offers (id, product_id, supplier_id, wholesale_price, wholesale_currency,
                                                 stock_quantity, active, platform, region, created_at, updated_at,
                                                 version)
                    VALUES ('%s', '%s', '%s', 9500, 'USD', 5, TRUE, NULL, 'BR', NOW(), NOW(), 0)
                    """.formatted(UUID.randomUUID(), LEGACY_PRODUCT_ID, LEGACY_SUPPLIER_ID)),
                    "platform must be mandatory after V11");
        }
    }
}
