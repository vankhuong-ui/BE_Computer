package com.example.MyProject.PRODUCT.service;

import com.example.MyProject.PRODUCT.dto.media.MediaUploadResponse;
import com.example.MyProject.PRODUCT.entity.MediaFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

public interface MediaStorageService {
    List<MediaUploadResponse> uploadImages(List<MultipartFile> files, String baseUrl);
    Optional<MediaFile> findMediaById(String id);
    MediaFile getMediaById(String id);
}
