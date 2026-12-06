package com.example.MyProject.AUTH.dto.auth.request;

public record LoginRequest(
        String gmail,
        String password,
        String portal
) {
    public LoginRequest(String gmail, String password) {
        this(gmail, password, null);
    }
}
