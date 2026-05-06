package com.global.trends.auth;

import com.global.trends.auth.AuthModels.AuthResponse;
import com.global.trends.auth.AuthModels.LoginRequest;
import com.global.trends.auth.AuthModels.RegisterRequest;
import com.global.trends.auth.AuthModels.UpdateProfileRequest;
import com.global.trends.auth.AuthModels.UserProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public AuthResponse register(@RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserProfile me(@RequestHeader("Authorization") String authorization) {
        return authService.profile(authService.requireUser(authorization));
    }

    @PatchMapping("/me")
    public UserProfile updateMe(
            @RequestHeader("Authorization") String authorization,
            @RequestBody UpdateProfileRequest request
    ) {
        return authService.updateProfile(authorization, request);
    }

    @PostMapping("/logout")
    public void logout(@RequestHeader("Authorization") String authorization) {
        authService.logout(authorization);
    }
}
