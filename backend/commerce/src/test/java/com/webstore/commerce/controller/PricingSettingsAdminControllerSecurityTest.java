package com.webstore.commerce.controller;

import com.webstore.commerce.config.SecurityConfig;
import com.webstore.commerce.dto.response.PricingSettingsResponse;
import com.webstore.commerce.service.PricingSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PricingSettingsAdminController.class, properties = "springdotenv.enabled=false")
@Import(SecurityConfig.class)
class PricingSettingsAdminControllerSecurityTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean PricingSettingsService service;

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanReadAndUpdatePricingMargin() throws Exception {
        when(service.get()).thenReturn(new PricingSettingsResponse(new BigDecimal("0.10000000"), Instant.now()));
        when(service.update(any())).thenReturn(new PricingSettingsResponse(new BigDecimal("0.15000000"), Instant.now()));
        mockMvc.perform(get("/api/v1/admin/settings/pricing")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/admin/settings/pricing").contentType(MediaType.APPLICATION_JSON)
                .content("{\"margin\":0.15}")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "SCOPE_CUSTOMER")
    void customerCannotReadOrUpdatePricingMargin() throws Exception {
        mockMvc.perform(get("/api/v1/admin/settings/pricing")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/settings/pricing").contentType(MediaType.APPLICATION_JSON)
                .content("{\"margin\":0.15}")).andExpect(status().isForbidden());
    }

    @Test
    void anonymousUserCannotReadPricingMargin() throws Exception {
        mockMvc.perform(get("/api/v1/admin/settings/pricing")).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousUserCannotUpdatePricingMargin() throws Exception {
        mockMvc.perform(put("/api/v1/admin/settings/pricing").contentType(MediaType.APPLICATION_JSON)
                .content("{\"margin\":0.15}")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void rejectsOutOfRangeMargin() throws Exception {
        mockMvc.perform(put("/api/v1/admin/settings/pricing").contentType(MediaType.APPLICATION_JSON)
                .content("{\"margin\":1.0}")).andExpect(status().isBadRequest());
    }
}
