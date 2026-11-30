package com.webstore.commerce.service;

import com.webstore.commerce.config.AwsProperties;
import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.ProductImage;
import com.webstore.commerce.exception.errors.BadRequestException;
import com.webstore.commerce.exception.errors.ExternalApiException;
import com.webstore.commerce.mapper.ProductImageMapper;
import com.webstore.commerce.repository.ProductImageRepository;
import com.webstore.commerce.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductImageServiceTest {

    @Mock
    private ProductImageRepository productImageRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Presigner s3Presigner;

    @Mock
    private ProductImageMapper productImageMapper;

    private ProductImageService service;

    @BeforeEach
    void setUp() {
        AwsProperties awsProperties = new AwsProperties();
        awsProperties.getS3().setBucket("test-bucket");
        service = new ProductImageService(
                productImageRepository,
                productRepository,
                awsProperties,
                s3Client,
                s3Presigner,
                productImageMapper
        );
        ReflectionTestUtils.setField(service, "maxFileSize", DataSize.ofMegabytes(5));
        ReflectionTestUtils.setField(service, "maxImagePerProduct", 12);
    }

    @Test
    void deleteStoredObjectsContinuesDeletingRemainingKeysWhenOneFails() {
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenAnswer(invocation -> {
            DeleteObjectRequest request = invocation.getArgument(0);
            if ("product-images/1/first.jpeg".equals(request.key())) {
                throw new RuntimeException("S3 delete failed");
            }
            return DeleteObjectResponse.builder().build();
        });

        List<String> keys = List.of(
                "product-images/1/first.jpeg",
                "product-images/1/second.jpeg",
                "product-images/1/third.jpeg"
        );

        assertDoesNotThrow(() -> service.deleteStoredObjects(keys));

        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client, times(3)).deleteObject(captor.capture());
        assertEquals(keys, captor.getAllValues().stream().map(DeleteObjectRequest::key).toList());
        assertTrue(captor.getAllValues().stream().allMatch(req -> "test-bucket".equals(req.bucket())));
    }

    @Test
    void uploadImportedImageUploadsToS3AndPersistsMetadata() {
        UUID productId = UUID.randomUUID();
        Product product = new Product();
        product.setId(productId);
        byte[] content = new byte[]{1, 2, 3, 4};

        when(productImageRepository.countByProductId(productId)).thenReturn(0L);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().build());

        String key = service.uploadImportedImage(content, "image/jpeg", "cover.jpg", product, 0);

        assertNotNull(key);
        assertTrue(key.startsWith("product-images/" + productId + "/"));
        assertTrue(key.endsWith(".jpeg"));

        verify(s3Client).putObject(
                argThat((PutObjectRequest req) -> "test-bucket".equals(req.bucket())
                        && key.equals(req.key())
                        && "image/jpeg".equals(req.contentType())),
                any(RequestBody.class)
        );
        verify(productImageRepository).save(argThat(image ->
                key.equals(image.getS3Key())
                        && "cover.jpg".equals(image.getOriginalFilename())
                        && "image/jpeg".equals(image.getContentType())
                        && Long.valueOf(4L).equals(image.getFileSize())
                        && Integer.valueOf(0).equals(image.getDisplayOrder())
                        && product.equals(image.getProduct())
        ));
        verify(s3Client, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void uploadImportedImageCompensatesS3ObjectWhenDatabaseSaveFails() {
        UUID productId = UUID.randomUUID();
        Product product = new Product();
        product.setId(productId);
        byte[] content = new byte[]{10, 20, 30};

        when(productImageRepository.countByProductId(productId)).thenReturn(0L);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().build());
        when(productImageRepository.save(any(ProductImage.class)))
                .thenThrow(new IllegalStateException("DB insert failed"));

        assertThrows(IllegalStateException.class,
                () -> service.uploadImportedImage(content, "image/png", "shot.png", product, 1));

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(putCaptor.capture(), any(RequestBody.class));
        String uploadedKey = putCaptor.getValue().key();

        verify(s3Client).deleteObject(argThat((DeleteObjectRequest req) ->
                "test-bucket".equals(req.bucket()) && uploadedKey.equals(req.key())));
    }

    @Test
    void uploadImportedImageThrowsExternalApiExceptionAndCompensatesWhenS3PutFails() {
        UUID productId = UUID.randomUUID();
        Product product = new Product();
        product.setId(productId);
        byte[] content = new byte[]{1, 2, 3};

        when(productImageRepository.countByProductId(productId)).thenReturn(0L);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(new RuntimeException("S3 unavailable"));

        assertThrows(ExternalApiException.class,
                () -> service.uploadImportedImage(content, "image/webp", "art.webp", product, 2));

        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
        verify(productImageRepository, never()).save(any());
    }

    @Test
    void uploadImportedImageRejectsInvalidInputAndExceedingLimit() {
        UUID productId = UUID.randomUUID();
        Product product = new Product();
        product.setId(productId);

        assertThrows(BadRequestException.class,
                () -> service.uploadImportedImage(new byte[0], "image/jpeg", "empty.jpg", product, 0));
        assertThrows(BadRequestException.class,
                () -> service.uploadImportedImage(new byte[]{1}, "image/gif", "anim.gif", product, 0));

        when(productImageRepository.countByProductId(productId))
                .thenReturn((long) ProductImageService.MAX_IMPORTED_IMAGES);
        assertThrows(BadRequestException.class,
                () -> service.uploadImportedImage(new byte[]{1}, "image/jpeg", "extra.jpg", product, 12));

        verifyNoInteractions(s3Client);
    }
}
