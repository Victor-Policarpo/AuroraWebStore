package com.webstore.commerce.controller;

import com.webstore.commerce.config.SecurityConfig;
import com.webstore.commerce.dto.response.ProductImageResponse;
import com.webstore.commerce.service.ProductImageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProductImageController.class, properties = "springdotenv.enabled=false")
@Import(SecurityConfig.class)
class ProductImageControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductImageService productImageService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanListProductImages() throws Exception {
        UUID productId = UUID.randomUUID();
        when(productImageService.getProductImages(productId)).thenReturn(List.of(
                new ProductImageResponse(
                        UUID.randomUUID(),
                        "cover.png",
                        MediaType.IMAGE_PNG_VALUE,
                        1024L,
                        Instant.now(),
                        "https://example.com/cover.png"
                )
        ));

        mockMvc.perform(get("/api/v1/admin/products/{id}/images", productId))
                .andExpect(status().isOk());

        verify(productImageService).getProductImages(productId);
    }

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanUploadProductImages() throws Exception {
        UUID productId = UUID.randomUUID();

        mockMvc.perform(multipart("/api/v1/admin/products/{id}/images", productId).file(sampleImageFile()))
                .andExpect(status().isCreated());

        verify(productImageService).uploadImages(anyList(), eq(productId));
    }

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanDeleteSingleProductImage() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID imageId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images/{imageId}", productId, imageId))
                .andExpect(status().isNoContent());

        verify(productImageService).deleteImage(productId, imageId);
    }

    @Test
    @WithMockUser(authorities = "SCOPE_ADMIN")
    void adminCanDeleteAllProductImages() throws Exception {
        UUID productId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images", productId))
                .andExpect(status().isNoContent());

        verify(productImageService).deleteAllImages(productId);
    }

    @Test
    @WithMockUser(authorities = "SCOPE_CUSTOMER")
    void customerCannotAccessProductImageEndpoints() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID imageId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/admin/products/{id}/images", productId))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/admin/products/{id}/images", productId).file(sampleImageFile()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images/{imageId}", productId, imageId))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images", productId))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productImageService);
    }

    @Test
    void anonymousUserCannotAccessProductImageEndpoints() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID imageId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/admin/products/{id}/images", productId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/v1/admin/products/{id}/images", productId).file(sampleImageFile()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images/{imageId}", productId, imageId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/admin/products/{productId}/images", productId))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productImageService);
    }

    private MockMultipartFile sampleImageFile() {
        return new MockMultipartFile(
                "file",
                "cover.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[]{1, 2, 3}
        );
    }
}
