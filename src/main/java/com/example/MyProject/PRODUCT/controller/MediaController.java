package com.example.MyProject.PRODUCT.controller;

import com.example.MyProject.PRODUCT.dto.media.MediaUploadResponse;
import com.example.MyProject.PRODUCT.entity.MediaFile;
import com.example.MyProject.PRODUCT.service.MediaStorageService;
import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/media")
public class MediaController extends BaseController {

    private final MediaStorageService mediaStorageService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<List<MediaUploadResponse>> uploadMedia(
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "file", required = false) MultipartFile singleFile
    ) {
        List<MultipartFile> batch = new ArrayList<>();
        if (files != null) {
            batch.addAll(files);
        }
        if (singleFile != null) {
            batch.add(singleFile);
        }
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return successDataResponse("Tải ảnh lên thành công", mediaStorageService.uploadImages(batch, baseUrl));
    }

    @GetMapping("/{id:.+}")
    public ResponseEntity<byte[]> serveMedia(@PathVariable("id") String id) {
        MediaFile media = mediaStorageService.findMediaById(id).orElse(null);
        if (media == null) {
            return ResponseEntity.notFound().build();
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(media.getContentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + media.getFileName() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                .body(media.getData());
    }
}
