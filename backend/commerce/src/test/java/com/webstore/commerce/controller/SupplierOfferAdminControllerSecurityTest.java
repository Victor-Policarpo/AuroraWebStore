package com.webstore.commerce.controller;

import com.webstore.commerce.config.SecurityConfig;
import com.webstore.commerce.service.SupplierOfferQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SupplierOfferAdminController.class, properties = "springdotenv.enabled=false")
@Import(SecurityConfig.class)
class SupplierOfferAdminControllerSecurityTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean SupplierOfferQueryService queryService;

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanListSupplierOffersForAProduct() throws Exception {
        UUID productId = UUID.randomUUID();
        when(queryService.findByProduct(eq(productId), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/admin/products/{productId}/supplier-offers", productId))
                .andExpect(status().isOk());

        verify(queryService).findByProduct(eq(productId), any());
    }

    @Test
    @WithMockUser(authorities = "SCOPE_CUSTOMER")
    void customerCannotListSupplierOffers() throws Exception {
        UUID productId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/admin/products/{productId}/supplier-offers", productId))
                .andExpect(status().isForbidden());
        verify(queryService, never()).findByProduct(any(), any());
    }

    @Test
    void anonymousUserCannotListSupplierOffers() throws Exception {
        UUID productId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/admin/products/{productId}/supplier-offers", productId))
                .andExpect(status().isUnauthorized());
        verify(queryService, never()).findByProduct(any(), any());
    }
}
