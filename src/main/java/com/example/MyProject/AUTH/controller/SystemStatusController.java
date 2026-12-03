package com.example.MyProject.AUTH.controller;

import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Ultra-lightweight in-memory keep-alive endpoint for Render health checks and cron pings.
 * Intentionally touches neither PostgreSQL nor Redis so Neon can auto-suspend when idle.
 */
@RestController
public class SystemStatusController extends BaseController {

    @GetMapping("/api/online")
    public ApiResponse<Map<String, String>> online() {
        return successDataResponse("OK", Map.of("status", "UP"));
    }
}
