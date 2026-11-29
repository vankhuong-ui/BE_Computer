package com.example.MyProject.AUTH.dto.auth.request;

public record ForgotPasswordRequest(String gmail, String code, String newPassword) {}
