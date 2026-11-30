package com.webstore.commerce.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "supplier_offers",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_supplier_offers_identity",
                        columnNames = {"product_id", "supplier_id", "platform", "region", "wholesale_currency"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class SupplierOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "external_product_id", length = 100)
    private String externalProductId;

    @Column(name = "platform", length = 100, nullable = false)
    private String platform;

    @Column(name = "region", length = 100, nullable = false)
    private String region;

    @Column(name = "wholesale_price", nullable = false)
    private Long wholesalePrice;

    @Column(name = "wholesale_currency", nullable = false, length = 3)
    private String wholesaleCurrency;

    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
