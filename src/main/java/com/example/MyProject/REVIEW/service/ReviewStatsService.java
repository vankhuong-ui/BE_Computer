package com.example.MyProject.REVIEW.service;

import com.example.MyProject.REVIEW.dto.review.ProductRatingSummary;

import java.util.List;
import java.util.Map;

public interface ReviewStatsService {
    Map<Long, ProductRatingSummary> getRatingSummariesByProductIds(List<Long> productIds);
}
