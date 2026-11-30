package com.webstore.commerce.service;

import com.webstore.commerce.dto.request.UpdatePricingSettingsRequest;
import com.webstore.commerce.entity.PricingSettings;
import com.webstore.commerce.exception.errors.BadRequestException;
import com.webstore.commerce.repository.PricingSettingsRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PricingSettingsServiceTest {
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    private final PricingSettingsRepository repository = mock(PricingSettingsRepository.class);
    private final ProductPricingService pricing = mock(ProductPricingService.class);
    private final PricingSettingsService service = new PricingSettingsService(repository, pricing);

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void readsPersistedGlobalMargin() {
        PricingSettings settings = settings("0.10000000");
        when(repository.findById((short) 1)).thenReturn(Optional.of(settings));
        var response = service.get();
        assertEquals(new BigDecimal("0.10000000"), response.margin());
    }

    @Test
    void returnsDefaultMarginInMemoryWithoutWritingWhenRowIsMissing() {
        when(repository.findById((short) 1)).thenReturn(Optional.empty());

        var response = service.get();

        assertEquals(new BigDecimal("0.10000000"), response.margin());
        assertNull(response.updatedAt());
        verify(repository, never()).save(any(PricingSettings.class));
    }

    @Test
    void updatesGlobalMarginAndRepricesWithinTheUpdateFlow() {
        PricingSettings settings = settings("0.10000000");
        when(repository.findById((short) 1)).thenReturn(Optional.of(settings));
        when(repository.save(settings)).thenReturn(settings);

        var response = service.update(new UpdatePricingSettingsRequest(new BigDecimal("0.15")));

        assertEquals(new BigDecimal("0.15000000"), response.margin());
        assertEquals(new BigDecimal("0.15000000"), settings.getMargin());
        verify(pricing).repriceAllProducts();
    }

    @Test
    void bootstrapsTheGlobalSettingsRowOnUpdateWhenMissing() {
        when(repository.findById((short) 1)).thenReturn(Optional.empty());
        when(repository.save(any(PricingSettings.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.update(new UpdatePricingSettingsRequest(new BigDecimal("0.20")));

        assertEquals(new BigDecimal("0.20000000"), response.margin());
        assertNotNull(response.updatedAt());
        verify(repository).save(argThat(settings -> settings.getId() == 1
                && new BigDecimal("0.20000000").equals(settings.getMargin())));
        verify(pricing).repriceAllProducts();
    }

    @Test
    void rejectsOutOfRangeAndOverPrecisionMarginsInServiceUpdate() {
        assertThrows(BadRequestException.class,
                () -> service.update(new UpdatePricingSettingsRequest(new BigDecimal("-0.01"))));
        assertThrows(BadRequestException.class,
                () -> service.update(new UpdatePricingSettingsRequest(new BigDecimal("0.91"))));
        assertThrows(BadRequestException.class,
                () -> service.update(new UpdatePricingSettingsRequest(new BigDecimal("0.123456789"))));
        assertThrows(BadRequestException.class,
                () -> service.update(new UpdatePricingSettingsRequest(null)));

        verify(repository, never()).save(any(PricingSettings.class));
        verify(pricing, never()).repriceAllProducts();
    }

    @Test
    void rejectsMarginsAboveTheSafeBusinessCeiling() {
        Set<ConstraintViolation<UpdatePricingSettingsRequest>> violations = validator.validate(
                new UpdatePricingSettingsRequest(new BigDecimal("0.95")));

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation -> violation.getMessage().contains("ceiling")));
    }

    @Test
    void rejectsMarginsThatExceedTheAllowedPrecision() {
        Set<ConstraintViolation<UpdatePricingSettingsRequest>> violations = validator.validate(
                new UpdatePricingSettingsRequest(new BigDecimal("0.123456789")));

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(violation -> violation.getPropertyPath().toString().equals("margin")));
    }

    private PricingSettings settings(String margin) {
        PricingSettings result = new PricingSettings();
        result.setId((short) 1);
        result.setMargin(new BigDecimal(margin));
        result.setUpdatedAt(Instant.now());
        return result;
    }
}
