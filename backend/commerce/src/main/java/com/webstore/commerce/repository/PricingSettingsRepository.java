package com.webstore.commerce.repository;

import com.webstore.commerce.entity.PricingSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PricingSettingsRepository extends JpaRepository<PricingSettings, Short> {
}
