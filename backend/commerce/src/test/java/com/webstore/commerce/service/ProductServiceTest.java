package com.webstore.commerce.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final UUID CATEGORY_ID = UUID.randomUUID();
    private static final UUID OTHER_CATEGORY_ID = UUID.randomUUID();
    private static final UUID PRODUCT_TYPE_ID = UUID.randomUUID();
    private static final UUID OTHER_PRODUCT_TYPE_ID = UUID.randomUUID();

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductTypeRepository productTypeRepository;

    @Mock
    private ProductPricingService pricingService;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        ProductMapper productMapper = Mappers.getMapper(ProductMapper.class);
        productService = new ProductService(
                productRepository, categoryRepository, productTypeRepository, productMapper, pricingService);
    }

    @Test
    @DisplayName("Should create a product with DRAFT as initial status when slug is unique")
    void createProduct() {
        CreateProductRequest dto = createRequest(null);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(category(CATEGORY_ID)));
        when(productTypeRepository.findById(PRODUCT_TYPE_ID))
                .thenReturn(Optional.of(productType(PRODUCT_TYPE_ID, true)));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product toSave = invocation.getArgument(0);
            toSave.setId(UUID.randomUUID());
            return toSave;
        });

        ProductResponse response = productService.create(dto);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        Product saved = captor.getValue();
        assertEquals("Cyberpunk 2077", saved.getName());
        assertEquals("cyberpunk-2077", saved.getSlug());
        assertEquals(CATEGORY_ID, saved.getCategory().getId());
        assertEquals(PRODUCT_TYPE_ID, saved.getProductType().getId());
        assertEquals(ProductStatus.DRAFT, saved.getStatus());
        assertNotNull(response.id());
        assertEquals(java.util.List.of(CATEGORY_ID), response.categoryIds());
        assertEquals(PRODUCT_TYPE_ID, response.productTypeId());
        assertEquals(ProductStatus.DRAFT, response.status());
        verify(productRepository, never()).existsByIgdbId(any());
    }

    @Test
    @DisplayName("Should reject duplicated IGDB ID on creation")
    void createProductThrowsExceptionWhenIgdbIdExists() {
        CreateProductRequest dto = createRequest(123L);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(productRepository.existsByIgdbId(123L)).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should reject duplicated Steam App ID on creation")
    void createProductThrowsExceptionWhenSteamAppIdExists() {
        CreateProductRequest dto = createRequest(null, 777L);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(productRepository.existsBySteamAppId(777L)).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw conflict when product slug already exists")
    void createProductThrowsExceptionWhenSlugExists() {
        CreateProductRequest dto = createRequest(null);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw not found when referenced category does not exist")
    void createProductThrowsExceptionWhenCategoryDoesNotExist() {
        CreateProductRequest dto = createRequest(null);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw not found when referenced product type does not exist")
    void createProductThrowsExceptionWhenProductTypeDoesNotExist() {
        CreateProductRequest dto = createRequest(null);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(category(CATEGORY_ID)));
        when(productTypeRepository.findById(PRODUCT_TYPE_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should reject a new product associated with an inactive product type")
    void createProductThrowsExceptionWhenProductTypeIsInactive() {
        CreateProductRequest dto = createRequest(null);
        when(productRepository.existsBySlug(dto.slug())).thenReturn(false);
        when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(category(CATEGORY_ID)));
        when(productTypeRepository.findById(PRODUCT_TYPE_ID))
                .thenReturn(Optional.of(productType(PRODUCT_TYPE_ID, false)));

        assertThrows(BadRequestException.class, () -> productService.create(dto));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw not found when product does not exist")
    void findByIdThrowsExceptionWhenProductDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.findById(id));
    }

    @Test
    @DisplayName("Should keep omitted fields and status unchanged on partial update")
    void updateProductOnlyChangesProvidedFields() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.ACTIVE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.update(
                id, new UpdateProductRequest("New Name", "New description", null, null, null, null,
                        null, null, null, null, null, null));

        assertEquals("New Name", response.name());
        assertEquals("New description", response.description());
        assertEquals("old-slug", response.slug());
        assertEquals(100L, response.basePrice());
        assertEquals(50L, response.igdbId());
        assertEquals(java.util.List.of(CATEGORY_ID), response.categoryIds());
        assertEquals(PRODUCT_TYPE_ID, response.productTypeId());
        assertEquals(ProductStatus.ACTIVE, response.status());
        verify(productRepository, never()).existsBySlugAndIdNot(any(), any());
        verify(productRepository, never()).existsByIgdbIdAndIdNot(any(), any());
        verify(categoryRepository, never()).findById(any());
        verify(productTypeRepository, never()).findById(any());
    }

    @Test
    @DisplayName("Should throw conflict when updated slug belongs to another product")
    void updateProductThrowsExceptionWhenSlugConflicts() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.existsBySlugAndIdNot("new-slug", id)).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, "new-slug", null, null, null,
                        null, null, null, null, null, null)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw conflict when updated IGDB ID belongs to another product")
    void updateProductThrowsExceptionWhenIgdbIdConflicts() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.existsByIgdbIdAndIdNot(999L, id)).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, 999L, null, null, null)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw conflict when updated Steam App ID belongs to another product")
    void updateProductThrowsExceptionWhenSteamAppIdConflicts() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.existsBySteamAppIdAndIdNot(777L, id)).thenReturn(true);

        assertThrows(ResourceAlreadyExistsException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, 777L, null, null)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should reject a manual price for an automatically priced product")
    void updateProductRejectsManualPriceForAutomaticallyPricedProduct() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.ACTIVE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(pricingService.hasCommercialIdentity(product)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        50_000L, null, null, null, null, null)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should allow a manual price on a draft product")
    void updateProductAllowsManualPriceForDraftProduct() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        50_000L, null, null, null, null, null));

        assertEquals(50_000L, response.basePrice());
        verify(pricingService, never()).repriceProducts(any());
    }

    @Test
    @DisplayName("Should throw not found when changing to a nonexistent category")
    void updateProductThrowsExceptionWhenCategoryDoesNotExist() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(OTHER_CATEGORY_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, null, OTHER_CATEGORY_ID, null)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should assign the new category when categoryId is provided on update")
    void updateProductAssignsNewCategory() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(OTHER_CATEGORY_ID)).thenReturn(Optional.of(category(OTHER_CATEGORY_ID)));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, null, OTHER_CATEGORY_ID, null));

        assertEquals(java.util.List.of(OTHER_CATEGORY_ID), response.categoryIds());
        assertEquals(OTHER_CATEGORY_ID, product.getCategory().getId());
    }

    @Test
    @DisplayName("Should assign the new product type when productTypeId is provided on update")
    void updateProductAssignsNewProductType() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productTypeRepository.findById(OTHER_PRODUCT_TYPE_ID))
                .thenReturn(Optional.of(productType(OTHER_PRODUCT_TYPE_ID, true)));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, null, null, OTHER_PRODUCT_TYPE_ID));

        assertEquals(OTHER_PRODUCT_TYPE_ID, response.productTypeId());
        assertEquals(OTHER_PRODUCT_TYPE_ID, product.getProductType().getId());
    }

    @Test
    @DisplayName("Should reject changing a product to an inactive product type")
    void updateProductThrowsExceptionWhenProductTypeIsInactive() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productTypeRepository.findById(OTHER_PRODUCT_TYPE_ID))
                .thenReturn(Optional.of(productType(OTHER_PRODUCT_TYPE_ID, false)));

        assertThrows(BadRequestException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, null, null, OTHER_PRODUCT_TYPE_ID)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should throw not found when changing to a nonexistent product type")
    void updateProductThrowsExceptionWhenProductTypeDoesNotExist() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productTypeRepository.findById(OTHER_PRODUCT_TYPE_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.update(
                id, new UpdateProductRequest(null, null, null, null, null, null,
                        null, null, null, null, null, OTHER_PRODUCT_TYPE_ID)));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should delegate activation to the pricing service")
    void updateStatusActivatesThroughPricingService() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        doAnswer(invocation -> {
            Product target = invocation.getArgument(0);
            target.setStatus(ProductStatus.ACTIVE);
            return null;
        }).when(pricingService).activateManually(product);

        ProductResponse response = productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.ACTIVE));

        assertEquals(ProductStatus.ACTIVE, product.getStatus());
        assertEquals(ProductStatus.ACTIVE, response.status());
        verify(pricingService).activateManually(product);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should reject manual OUT_OF_STOCK while an eligible offer exists")
    void updateStatusRejectsManualOutOfStockWithEligibleOffer() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.ACTIVE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(pricingService.hasCommercialIdentity(product)).thenReturn(true);
        when(pricingService.hasEligibleOffer(product)).thenReturn(true);

        assertThrows(ResourceStateConflictException.class, () -> productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.OUT_OF_STOCK)));

        assertEquals(ProductStatus.ACTIVE, product.getStatus());
        assertEquals(100L, product.getBasePrice());
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should reject manual OUT_OF_STOCK from DRAFT when commercial identity is incomplete")
    void updateStatusRejectsManualOutOfStockWithoutCommercialIdentity() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.DRAFT);
        product.setPlatform(null);
        product.setRegion(null);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(pricingService.hasCommercialIdentity(product)).thenReturn(false);

        assertThrows(ResourceStateConflictException.class, () -> productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.OUT_OF_STOCK)));

        assertEquals(ProductStatus.DRAFT, product.getStatus());
        verify(pricingService, never()).hasEligibleOffer(any());
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    @DisplayName("Should allow OUT_OF_STOCK and clear the price when no eligible offer exists")
    void updateStatusAllowsOutOfStockWithoutEligibleOffer() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.ACTIVE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(pricingService.hasCommercialIdentity(product)).thenReturn(true);
        when(pricingService.hasEligibleOffer(product)).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.OUT_OF_STOCK));

        assertEquals(ProductStatus.OUT_OF_STOCK, response.status());
        assertNull(product.getBasePrice());
    }

    @Test
    @DisplayName("Should clear the price when moving a product back to DRAFT")
    void updateStatusToDraftClearsPrice() {
        UUID id = UUID.randomUUID();
        Product product = product(id, ProductStatus.ACTIVE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.DRAFT));

        assertEquals(ProductStatus.DRAFT, response.status());
        assertNull(product.getBasePrice());
    }

    @Test
    @DisplayName("Should throw not found when updating status of a missing product")
    void updateStatusThrowsExceptionWhenProductDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> productService.updateStatus(
                id, new UpdateProductStatusRequest(ProductStatus.ACTIVE)));
    }

    private CreateProductRequest createRequest(Long igdbId) {
        return createRequest(igdbId, null);
    }

    private CreateProductRequest createRequest(Long igdbId, Long steamAppId) {
        return new CreateProductRequest(
                CATEGORY_ID, PRODUCT_TYPE_ID, "Cyberpunk 2077", "A role-playing game", "cyberpunk-2077",
                "CD Projekt", "PC", "GLOBAL", 24999L, "BRL", igdbId, steamAppId);
    }

    private Category category(UUID id) {
        Category category = new Category();
        category.setId(id);
        return category;
    }

    private ProductType productType(UUID id, boolean active) {
        ProductType productType = new ProductType();
        productType.setId(id);
        productType.setName("GAME");
        productType.setActive(active);
        return productType;
    }

    private Product product(UUID id, ProductStatus status) {
        Product product = new Product();
        product.setId(id);
        product.setCategory(category(CATEGORY_ID));
        product.setProductType(productType(PRODUCT_TYPE_ID, true));
        product.setName("Old Name");
        product.setDescription("Old description");
        product.setSlug("old-slug");
        product.setBrand("Old brand");
        product.setPlatform("PC");
        product.setRegion("GLOBAL");
        product.setBasePrice(100L);
        product.setBaseCurrency("BRL");
        product.setStatus(status);
        product.setIgdbId(50L);
        product.setSteamAppId(40L);
        return product;
    }
}
