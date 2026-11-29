package com.example.MyProject.REVIEW.service.impl;

import com.example.MyProject.REVIEW.dto.review.ProductRatingSummary;
import com.example.MyProject.REVIEW.repository.ReviewRepository;
import com.example.MyProject.REVIEW.service.ReviewStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReviewStatsServiceImpl implements ReviewStatsService {

    private final ReviewRepository reviewRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ProductRatingSummary> getRatingSummariesByProductIds(List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = reviewRepository.findRatingSummariesByProductIds(productIds);
        Map<Long, ProductRatingSummary> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row == null || row.length < 3 || row[0] == null) continue;
            Long pid = ((Number) row[0]).longValue();
            double rawAvg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            double roundedAvg = Math.round(rawAvg * 10.0) / 10.0;
            long count = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            if (count > 0) {
                map.put(pid, new ProductRatingSummary(pid, roundedAvg, count));
            }
        }
        return map;
    }
}
