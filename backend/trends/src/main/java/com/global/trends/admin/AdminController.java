package com.global.trends.admin;

import com.global.trends.admin.AdminModels.AdminSummary;
import com.global.trends.admin.AdminModels.SettingDto;
import com.global.trends.admin.AdminModels.SettingsResponse;
import com.global.trends.admin.AdminModels.UpdateSettingRequest;
import com.global.trends.admin.AdminModels.UpdateUserRequest;
import com.global.trends.admin.AdminModels.UsersResponse;
import com.global.trends.auth.AuthModels.UserProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/summary")
    public AdminSummary summary(@RequestHeader("Authorization") String authorization) {
        return adminService.summary(authorization);
    }

    @GetMapping("/settings")
    public SettingsResponse settings(@RequestHeader("Authorization") String authorization) {
        return adminService.settings(authorization);
    }

    @PatchMapping("/settings/{key}")
    public SettingDto updateSetting(
            @RequestHeader("Authorization") String authorization,
            @PathVariable String key,
            @RequestBody UpdateSettingRequest request
    ) {
        return adminService.updateSetting(authorization, key, request);
    }

    @GetMapping("/users")
    public UsersResponse users(@RequestHeader("Authorization") String authorization) {
        return adminService.users(authorization);
    }

    @PatchMapping("/users/{id}")
    public UserProfile updateUser(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id,
            @RequestBody UpdateUserRequest request
    ) {
        return adminService.updateUser(authorization, id, request);
    }

    @DeleteMapping("/users/{id}")
    public void deleteUser(@RequestHeader("Authorization") String authorization, @PathVariable Long id) {
        adminService.deleteUser(authorization, id);
    }
}
