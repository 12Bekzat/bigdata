package com.global.trends.auth;

import java.time.Instant;

public final class AuthModels {
    private AuthModels() {
    }

    public record RegisterRequest(String name, String email, String password) {
    }

    public record LoginRequest(String email, String password) {
    }

    public record UpdateProfileRequest(String name, String email) {
    }

    public record AuthResponse(String token, UserProfile user) {
    }

    public record UserProfile(Long id, String name, String email, String role, boolean active, Instant createdAt) {
    }
}
