package com.webstore.commerce.repository;

import com.webstore.commerce.entity.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    List<Supplier> findByActiveTrue();

    Optional<Supplier> findByCode(String code);
}
