package com.global.trends.admin;

import com.global.trends.auth.AuthModels.UserProfile;

import java.util.List;

public final class AdminModels {
    private AdminModels() {
    }

    public record SettingDto(String key, String value, String type, String description) {
    }

    public record SettingsResponse(List<SettingDto> settings) {
    }

    public record UpdateSettingRequest(String value) {
    }

    public record AdminSummary(long users, long snapshots, long liveArticles, long settings, String systemMode) {
    }

    public record UsersResponse(List<UserProfile> users) {
    }

    public record UpdateUserRequest(String role, Boolean active) {
    }
}
