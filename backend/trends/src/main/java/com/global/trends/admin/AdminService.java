package com.global.trends.admin;

import com.global.trends.admin.AdminModels.AdminSummary;
import com.global.trends.admin.AdminModels.SettingDto;
import com.global.trends.admin.AdminModels.SettingsResponse;
import com.global.trends.admin.AdminModels.UpdateSettingRequest;
import com.global.trends.admin.AdminModels.UpdateUserRequest;
import com.global.trends.admin.AdminModels.UsersResponse;
import com.global.trends.auth.AuthModels.UserProfile;
import com.global.trends.auth.AuthService;
import com.global.trends.persistence.AppSettingEntity;
import com.global.trends.persistence.AppSettingRepository;
import com.global.trends.persistence.AuthTokenRepository;
import com.global.trends.persistence.LiveArticleRepository;
import com.global.trends.persistence.TrendSnapshotRepository;
import com.global.trends.persistence.UserAccountEntity;
import com.global.trends.persistence.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class AdminService {
    private final AuthService authService;
    private final AppSettingRepository appSettingRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuthTokenRepository authTokenRepository;
    private final TrendSnapshotRepository trendSnapshotRepository;
    private final LiveArticleRepository liveArticleRepository;

    public AdminService(AuthService authService,
                        AppSettingRepository appSettingRepository,
                        UserAccountRepository userAccountRepository,
                        AuthTokenRepository authTokenRepository,
                        TrendSnapshotRepository trendSnapshotRepository,
                        LiveArticleRepository liveArticleRepository) {
        this.authService = authService;
        this.appSettingRepository = appSettingRepository;
        this.userAccountRepository = userAccountRepository;
        this.authTokenRepository = authTokenRepository;
        this.trendSnapshotRepository = trendSnapshotRepository;
        this.liveArticleRepository = liveArticleRepository;
    }

    @Transactional
    public SettingsResponse settings(String authorization) {
        authService.requireAdmin(authorization);
        ensureDefaults();
        return new SettingsResponse(appSettingRepository.findAll().stream().map(this::toDto).toList());
    }

    @Transactional
    public SettingDto updateSetting(String authorization, String key, UpdateSettingRequest request) {
        authService.requireAdmin(authorization);
        ensureDefaults();
        AppSettingEntity setting = appSettingRepository.findById(key)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Setting not found"));
        setting.setValue(request.value() == null ? "" : request.value());
        return toDto(appSettingRepository.save(setting));
    }

    @Transactional
    public AdminSummary summary(String authorization) {
        authService.requireAdmin(authorization);
        ensureDefaults();
        String mode = appSettingRepository.findById("system.mode").map(AppSettingEntity::getValue).orElse("research");
        return new AdminSummary(
                userAccountRepository.count(),
                trendSnapshotRepository.count(),
                liveArticleRepository.count(),
                appSettingRepository.count(),
                mode
        );
    }

    public UsersResponse users(String authorization) {
        authService.requireAdmin(authorization);
        List<UserProfile> users = userAccountRepository.findAll().stream()
                .map(authService::profile)
                .toList();
        return new UsersResponse(users);
    }

    @Transactional
    public UserProfile updateUser(String authorization, Long id, UpdateUserRequest request) {
        UserAccountEntity current = authService.requireAdmin(authorization);
        UserAccountEntity user = userAccountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (request.role() != null && !request.role().isBlank()) {
            String role = request.role().trim().toUpperCase();
            if (!role.equals("ADMIN") && !role.equals("USER")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be ADMIN or USER");
            }
            user.setRole(role);
        }
        if (request.active() != null) {
            if (current.getId().equals(user.getId()) && !request.active()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot disable your own account");
            }
            user.setActive(request.active());
        }
        return authService.profile(userAccountRepository.save(user));
    }

    @Transactional
    public void deleteUser(String authorization, Long id) {
        authService.requireAdmin(authorization);
        if (!userAccountRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        authTokenRepository.deleteByUserId(id);
        userAccountRepository.deleteById(id);
    }

    private void ensureDefaults() {
        Map<String, AppSettingEntity> defaults = Map.of(
                "system.mode", new AppSettingEntity("system.mode", "research", "select", "System operating mode: research, demo or production"),
                "trend.refreshSeconds", new AppSettingEntity("trend.refreshSeconds", "60", "number", "Dashboard refresh interval in seconds"),
                "trend.defaultRegion", new AppSettingEntity("trend.defaultRegion", "Global", "text", "Default region selected for new users"),
                "alerts.minMomentum", new AppSettingEntity("alerts.minMomentum", "78", "number", "Minimum momentum score for alerting"),
                "sources.gdeltEnabled", new AppSettingEntity("sources.gdeltEnabled", "true", "boolean", "Enable GDELT live collector"),
                "sources.hackerNewsBackup", new AppSettingEntity("sources.hackerNewsBackup", "true", "boolean", "Enable Hacker News live backup"),
                "governance.dataRetentionDays", new AppSettingEntity("governance.dataRetentionDays", "30", "number", "Retention period for stored trend snapshots")
        );
        defaults.forEach((key, value) -> appSettingRepository.findById(key).orElseGet(() -> appSettingRepository.save(value)));
    }

    private SettingDto toDto(AppSettingEntity entity) {
        return new SettingDto(entity.getKey(), entity.getValue(), entity.getType(), entity.getDescription());
    }
}
