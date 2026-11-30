package com.webstore.commerce.service;

import com.webstore.commerce.dto.response.SupplierOfferAdminResponse;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.exception.errors.ResourceNotFoundException;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class SupplierOfferQueryService {

    private final ProductRepository productRepository;
    private final SupplierOfferRepository offerRepository;

    public SupplierOfferQueryService(ProductRepository productRepository, SupplierOfferRepository offerRepository) {
        this.productRepository = productRepository;
        this.offerRepository = offerRepository;
    }

    @Transactional(readOnly = true)
    public Page<SupplierOfferAdminResponse> findByProduct(UUID productId, Pageable pageable) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }
        return offerRepository.findPageWithSupplierByProductId(productId, pageable)
                .map(this::toResponse);
    }

    private SupplierOfferAdminResponse toResponse(SupplierOffer offer) {
        return new SupplierOfferAdminResponse(
                offer.getId(),
                offer.getSupplier().getCode(),
                offer.getExternalProductId(),
                offer.getPlatform(),
                offer.getRegion(),
                BigDecimal.valueOf(offer.getWholesalePrice(), 2),
                offer.getWholesaleCurrency(),
                offer.getStockQuantity(),
                offer.isActive()
        );
    }
}
