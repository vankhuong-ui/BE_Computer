package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.media.MediaUploadResponse;
import com.example.MyProject.PRODUCT.entity.MediaFile;
import com.example.MyProject.PRODUCT.repository.MediaFileRepository;
import com.example.MyProject.PRODUCT.service.MediaStorageService;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MediaStorageServiceImpl implements MediaStorageService {

    private static final long MAX_FILE_BYTES = 5L * 1024L * 1024L; // 5MB per image
    private static final int MAX_FILES_PER_REQUEST = 10;

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "image/gif",
            "image/svg+xml"
    );

    private static final Map<String, String> EXT_BY_TYPE = Map.of(
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp",
            "image/gif", ".gif",
            "image/svg+xml", ".svg"
    );

    private final MediaFileRepository mediaFileRepository;

    @Override
    @Transactional
    public List<MediaUploadResponse> uploadImages(List<MultipartFile> files, String baseUrl) {
        if (files == null || files.isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất 1 tệp ảnh từ máy tính để tải lên.");
        }
        List<MultipartFile> nonEmpty = files.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();
        if (nonEmpty.isEmpty()) {
            throw new BusinessException("Tệp ảnh tải lên đang trống.");
        }
        if (nonEmpty.size() > MAX_FILES_PER_REQUEST) {
            throw new BusinessException("Tối đa tải lên " + MAX_FILES_PER_REQUEST + " ảnh mỗi lần.");
        }

        String normalizedBase = (baseUrl != null && !baseUrl.isBlank())
                ? baseUrl.replaceAll("/+$", "")
                : "";

        List<MediaUploadResponse> responses = new ArrayList<>(nonEmpty.size());
        for (MultipartFile file : nonEmpty) {
            if (file.getSize() > MAX_FILE_BYTES) {
                throw new BusinessException("Ảnh \"" + safeFileName(file.getOriginalFilename()) + "\" vượt quá dung lượng tối đa 5MB.");
            }
            String contentType = resolveContentType(file);
            if (!ALLOWED_TYPES.contains(contentType)) {
                throw new BusinessException("Định dạng ảnh không hỗ trợ (chỉ nhận JPG, PNG, WEBP, GIF, SVG).");
            }

            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException e) {
                throw new BusinessException("Không thể đọc dữ liệu ảnh tải lên: " + e.getMessage());
            }

            if ("image/svg+xml".equals(contentType)) {
                String svgContent = new String(bytes, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                if (svgContent.contains("<script") || svgContent.contains("javascript:") || svgContent.contains("onload=")) {
                    throw new BusinessException("Tệp SVG chứa mã thực thi không an toàn.");
                }
            }

            String canonicalType = "image/jpg".equals(contentType) ? "image/jpeg" : contentType;
            String ext = EXT_BY_TYPE.getOrDefault(canonicalType, ".img");
            String mediaId = UUID.randomUUID().toString().replace("-", "") + ext;
            String safeName = safeFileName(file.getOriginalFilename());

            MediaFile entity = MediaFile.builder()
                    .id(mediaId)
                    .fileName(safeName)
                    .contentType(canonicalType)
                    .fileSize((long) bytes.length)
                    .data(bytes)
                    .createdAt(LocalDateTime.now())
                    .build();

            mediaFileRepository.save(entity);
            String fullUrl = normalizedBase + "/api/media/" + mediaId;
            responses.add(new MediaUploadResponse(mediaId, fullUrl, safeName, canonicalType, bytes.length));
        }
        return responses;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MediaFile> findMediaById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return mediaFileRepository.findById(id.trim());
    }

    @Override
    @Transactional(readOnly = true)
    public MediaFile getMediaById(String id) {
        if (id == null || id.isBlank()) {
            throw new BusinessException("Thiếu mã tệp hình ảnh");
        }
        return findMediaById(id)
                .orElseThrow(() -> new BusinessException("Không tìm thấy hình ảnh: " + id));
    }

    private String resolveContentType(MultipartFile file) {
        String ct = file.getContentType();
        if (ct != null && !ct.isBlank()) {
            return ct.trim().toLowerCase(Locale.ROOT);
        }
        String name = safeFileName(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private String safeFileName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "image";
        }
        String cleaned = raw.replace('\\', '/');
        int slashIdx = cleaned.lastIndexOf('/');
        if (slashIdx >= 0) {
            cleaned = cleaned.substring(slashIdx + 1);
        }
        cleaned = cleaned.replaceAll("[^a-zA-Z0-9._-]", "_");
        return cleaned.length() > 180 ? cleaned.substring(cleaned.length() - 180) : cleaned;
    }
}
