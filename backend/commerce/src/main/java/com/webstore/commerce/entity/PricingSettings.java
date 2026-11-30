package com.webstore.commerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "pricing_settings")
@Getter
@Setter
@NoArgsConstructor
public class PricingSettings {
    @Id
    @Column(name = "id")
    private Short id = 1;

    @Column(name = "margin", nullable = false, precision = 10, scale = 8)
    private BigDecimal margin;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
