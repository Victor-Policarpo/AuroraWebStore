package com.webstore.commerce.repository;

import com.webstore.commerce.entity.SupplierOffer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierOfferRepository extends JpaRepository<SupplierOffer, UUID> {

    Optional<SupplierOffer> findByProductIdAndSupplierIdAndPlatformAndRegionAndWholesaleCurrency(
            UUID productId, UUID supplierId, String platform, String region, String wholesaleCurrency);

    List<SupplierOffer> findAllBySupplierId(UUID supplierId);

    List<SupplierOffer> findAllBySupplierIdAndActiveTrue(UUID supplierId);

    List<SupplierOffer> findAllByProductId(UUID productId);

    @Query("""
            SELECT offer FROM SupplierOffer offer
            JOIN FETCH offer.supplier
            WHERE offer.product.id = :productId
            """)
    List<SupplierOffer> findAllByProductIdWithSupplier(@Param("productId") UUID productId);

    @Query(
            value = """
                    SELECT offer FROM SupplierOffer offer
                    JOIN FETCH offer.supplier supplier
                    WHERE offer.product.id = :productId
                    """,
            countQuery = """
                    SELECT COUNT(offer) FROM SupplierOffer offer
                    WHERE offer.product.id = :productId
                    """
    )
    Page<SupplierOffer> findPageWithSupplierByProductId(@Param("productId") UUID productId, Pageable pageable);
}
