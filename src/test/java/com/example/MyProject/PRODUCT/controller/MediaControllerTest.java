package com.example.MyProject.PRODUCT.controller;

import com.example.MyProject.PRODUCT.entity.MediaFile;
import com.example.MyProject.PRODUCT.service.MediaStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaControllerTest {

    @Mock
    private MediaStorageService mediaStorageService;

    @InjectMocks
    private MediaController mediaController;

    @Test
    void serveMedia_shouldReturn404WhenMissing() {
        when(mediaStorageService.findMediaById("missing.png")).thenReturn(Optional.empty());

        ResponseEntity<byte[]> response = mediaController.serveMedia("missing.png");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNull(response.getBody());
    }

    @Test
    void serveMedia_shouldReturn200WithContentWhenFound() {
        byte[] content = new byte[]{1, 2, 3, 4};
        MediaFile media = MediaFile.builder()
                .id("demo.png")
                .fileName("demo.png")
                .contentType("image/png")
                .fileSize((long) content.length)
                .data(content)
                .build();
        when(mediaStorageService.findMediaById("demo.png")).thenReturn(Optional.of(media));

        ResponseEntity<byte[]> response = mediaController.serveMedia("demo.png");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        assertEquals("nosniff", response.getHeaders().getFirst("X-Content-Type-Options"));
        assertArrayEquals(content, response.getBody());
    }
}
