package com.webstore.commerce.service;

import com.webstore.commerce.domain.CommercialVocabulary;
import com.webstore.commerce.dto.request.CreateProductRequest;
import com.webstore.commerce.dto.request.UpdateProductRequest;
import com.webstore.commerce.dto.request.UpdateProductStatusRequest;
import com.webstore.commerce.dto.response.ProductResponse;
import com.webstore.commerce.entity.Category;
import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.ProductType;
import com.webstore.commerce.entity.enums.ProductStatus;
import com.webstore.commerce.exception.errors.BadRequestException;
import com.webstore.commerce.exception.errors.ResourceAlreadyExistsException;
import com.webstore.commerce.exception.errors.ResourceNotFoundException;
import com.webstore.commerce.exception.errors.ResourceStateConflictException;
import com.webstore.commerce.mapper.ProductMapper;
import com.webstore.commerce.repository.CategoryRepository;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.ProductTypeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductTypeRepository productTypeRepository;
    private final ProductMapper productMapper;
    private final ProductPricingService pricingService;

    @Autowired
    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository,
                          ProductTypeRepository productTypeRepository, ProductMapper productMapper,
                          ProductPricingService pricingService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.productTypeRepository = productTypeRepository;
        this.productMapper = productMapper;
        this.pricingService = pricingService;
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        if (productRepository.existsBySlug(request.slug())) {
            throw new ResourceAlreadyExistsException("Product with this slug already exists");
        }
        if (request.igdbId() != null && productRepository.existsByIgdbId(request.igdbId())) {
            throw new ResourceAlreadyExistsException("Product with this IGDB ID already exists");
        }
        if (request.steamAppId() != null && productRepository.existsBySteamAppId(request.steamAppId())) {
            throw new ResourceAlreadyExistsException("Product with this Steam App ID already exists");
        }
        Product product = productMapper.toEntity(request);
        product.setPlatform(CommercialVocabulary.normalizePlatform(product.getPlatform()));
        product.setRegion(CommercialVocabulary.normalizeRegion(product.getRegion()));
        if (product.getBaseCurrency() == null || product.getBaseCurrency().isBlank()) {
            product.setBaseCurrency("BRL");
        }
        if (request.categoryIds() != null && !request.categoryIds().isEmpty()) {
            product.setCategories(new LinkedHashSet<>(getCategories(request.categoryIds())));
        } else if (request.categoryId() != null) {
            product.setCategories(new LinkedHashSet<>(List.of(getCategory(request.categoryId()))));
        } else {
            throw new BadRequestException("At least one category is required");
        }
        product.setProductType(getProductType(request.productTypeId()));
        product.setStatus(ProductStatus.DRAFT);
        return productMapper.toResponse(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> findAll(ProductStatus status, UUID categoryId, Pageable pageable) {
        return productRepository.search(status, categoryId, pageable).map(productMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse findById(UUID id) {
        return productMapper.toResponse(getProduct(id));
    }

    @Transactional
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        Product product = getProduct(id);
        if (request.slug() != null && !request.slug().equals(product.getSlug())
                && productRepository.existsBySlugAndIdNot(request.slug(), id)) {
            throw new ResourceAlreadyExistsException("Product with this slug already exists");
        }
        if (request.igdbId() != null && !request.igdbId().equals(product.getIgdbId())
                && productRepository.existsByIgdbIdAndIdNot(request.igdbId(), id)) {
            throw new ResourceAlreadyExistsException("Product with this IGDB ID already exists");
        }
        if (request.steamAppId() != null && !request.steamAppId().equals(product.getSteamAppId())
                && productRepository.existsBySteamAppIdAndIdNot(request.steamAppId(), id)) {
            throw new ResourceAlreadyExistsException("Product with this Steam App ID already exists");
        }
        if (request.basePrice() != null && isAutomaticallyPriced(product)) {
            throw new BadRequestException("This product's price is calculated automatically from the margin and "
                    + "supplier offers. Use the pricing settings or an explicit manual override flow instead.");
        }

        productMapper.updateEntity(request, product);
        if (request.platform() != null) {
            product.setPlatform(CommercialVocabulary.normalizePlatform(request.platform()));
        }
        if (request.region() != null) {
            product.setRegion(CommercialVocabulary.normalizeRegion(request.region()));
        }
        if (request.categoryIds() != null) {
            product.setCategories(new LinkedHashSet<>(getCategories(request.categoryIds())));
        } else if (request.categoryId() != null) {
            product.setCategories(new LinkedHashSet<>(List.of(getCategory(request.categoryId()))));
        }
        if (request.productTypeId() != null) {
            product.setProductType(getProductType(request.productTypeId()));
        }
        Product saved = productRepository.save(product);
        if (saved.getStatus() == ProductStatus.ACTIVE || saved.getStatus() == ProductStatus.OUT_OF_STOCK) {
            pricingService.repriceProducts(Set.of(saved.getId()));
        }
        return productMapper.toResponse(saved);
    }

    @Transactional
    public ProductResponse updateStatus(UUID id, UpdateProductStatusRequest request) {
        Product product = getProduct(id);
        if (request.status() == null) {
            throw new BadRequestException("Product status is required.");
        }

        switch (request.status()) {
            case ACTIVE -> pricingService.activateManually(product);
            case OUT_OF_STOCK -> {
                if (!pricingService.hasCommercialIdentity(product)) {
                    throw new ResourceStateConflictException(
                            "Platform, region and a valid sale currency are required before marking a product as OUT_OF_STOCK.");
                }
                if (pricingService.hasEligibleOffer(product)) {
                    throw new ResourceStateConflictException(
                            "OUT_OF_STOCK is derived from supplier availability and cannot be set manually while "
                                    + "an eligible offer exists. Use INACTIVE to pause sales.");
                }
                product.setBasePrice(null);
                product.setStatus(ProductStatus.OUT_OF_STOCK);
                productRepository.save(product);
            }
            case DRAFT -> {
                product.setBasePrice(null);
                product.setStatus(ProductStatus.DRAFT);
                productRepository.save(product);
            }
            case INACTIVE -> {
                product.setStatus(ProductStatus.INACTIVE);
                productRepository.save(product);
            }
        }
        return productMapper.toResponse(product);
    }

    private boolean isAutomaticallyPriced(Product product) {
        return (product.getStatus() == ProductStatus.ACTIVE || product.getStatus() == ProductStatus.OUT_OF_STOCK)
                && pricingService.hasCommercialIdentity(product);
    }

    private Category getCategory(UUID id) {
        return categoryRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException("Category not found")
        );
    }

    private List<Category> getCategories(List<UUID> ids) {
        List<Category> categories = categoryRepository.findAllById(ids);
        if (categories.size() != new LinkedHashSet<>(ids).size()) {
            throw new ResourceNotFoundException("One or more categories were not found");
        }
        return categories;
    }

    private ProductType getProductType(UUID id) {
        ProductType productType = productTypeRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException("Product type not found")
        );
        if (!productType.isActive()) {
            throw new BadRequestException("Product type is inactive");
        }
        return productType;
    }

    private Product getProduct(UUID id) {
        return productRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException("Product not found")
        );
    }
}
