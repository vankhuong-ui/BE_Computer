package com.example.MyProject.PRODUCT.dto.media;

public record MediaUploadResponse(
        String id,
        String url,
        String fileName,
        String contentType,
        long fileSize
) {
}
