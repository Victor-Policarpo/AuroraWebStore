package com.webstore.commerce.controller;

import com.webstore.commerce.config.SecurityConfig;
import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import com.webstore.commerce.service.SupplierService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SupplierAdminController.class, properties = "springdotenv.enabled=false")
@Import(SecurityConfig.class)
class SupplierAdminControllerSecurityTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean SupplierService supplierService;

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanTriggerASupplierSynchronization() throws Exception {
        when(supplierService.synchronizeOffers()).thenReturn(new SupplierSyncResult(3, 2, List.of()));

        mockMvc.perform(post("/api/v1/admin/suppliers/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offersSaved").value(3))
                .andExpect(jsonPath("$.availableOffers").value(2));

        verify(supplierService).synchronizeOffers();
    }

    @Test
    @WithMockUser(authorities = "SCOPE_CUSTOMER")
    void customerCannotTriggerASupplierSynchronization() throws Exception {
        mockMvc.perform(post("/api/v1/admin/suppliers/sync")).andExpect(status().isForbidden());
        verify(supplierService, never()).synchronizeOffers();
    }

    @Test
    void anonymousUserCannotTriggerASupplierSynchronization() throws Exception {
        mockMvc.perform(post("/api/v1/admin/suppliers/sync")).andExpect(status().isUnauthorized());
        verify(supplierService, never()).synchronizeOffers();
    }
}
