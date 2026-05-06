package com.global.trends.auth;

import com.global.trends.auth.AuthModels.AuthResponse;
import com.global.trends.auth.AuthModels.LoginRequest;
import com.global.trends.auth.AuthModels.RegisterRequest;
import com.global.trends.auth.AuthModels.UpdateProfileRequest;
import com.global.trends.auth.AuthModels.UserProfile;
import com.global.trends.persistence.AuthTokenEntity;
import com.global.trends.persistence.AuthTokenRepository;
import com.global.trends.persistence.UserAccountEntity;
import com.global.trends.persistence.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private final UserAccountRepository userAccountRepository;
    private final AuthTokenRepository authTokenRepository;

    public AuthService(UserAccountRepository userAccountRepository, AuthTokenRepository authTokenRepository) {
        this.userAccountRepository = userAccountRepository;
        this.authTokenRepository = authTokenRepository;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        validateRegistration(request.name(), email, request.password());
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        String role = userAccountRepository.count() == 0 ? "ADMIN" : "USER";
        UserAccountEntity user = userAccountRepository.save(new UserAccountEntity(
                request.name().trim(),
                email,
                hashPassword(request.password()),
                role
        ));
        return issueToken(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAccountEntity user = userAccountRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!user.isActive() || !hashPassword(request.password()).equals(user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return issueToken(user);
    }

    public UserAccountEntity requireUser(String authorizationHeader) {
        String token = bearerToken(authorizationHeader);
        AuthTokenEntity tokenEntity = authTokenRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid token"));
        if (tokenEntity.getExpiresAt().isBefore(Instant.now())) {
            authTokenRepository.delete(tokenEntity);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token expired");
        }
        UserAccountEntity user = userAccountRepository.findById(tokenEntity.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "User is disabled");
        }
        return user;
    }

    public UserAccountEntity requireAdmin(String authorizationHeader) {
        UserAccountEntity user = requireUser(authorizationHeader);
        if (!"ADMIN".equals(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required");
        }
        return user;
    }

    @Transactional
    public void logout(String authorizationHeader) {
        authTokenRepository.deleteByToken(bearerToken(authorizationHeader));
    }

    public UserProfile profile(UserAccountEntity user) {
        return new UserProfile(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive(), user.getCreatedAt());
    }

    @Transactional
    public UserProfile updateProfile(String authorizationHeader, UpdateProfileRequest request) {
        UserAccountEntity user = requireUser(authorizationHeader);
        String name = request.name() == null ? "" : request.name().trim();
        String email = normalizeEmail(request.email());
        if (name.length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must contain at least 2 characters");
        }
        if (!email.contains("@") || email.length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid email is required");
        }
        userAccountRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(user.getId()))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
                });
        user.setName(name);
        user.setEmail(email);
        return profile(userAccountRepository.save(user));
    }

    private AuthResponse issueToken(UserAccountEntity user) {
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        authTokenRepository.save(new AuthTokenEntity(token, user.getId(), Instant.now().plus(7, ChronoUnit.DAYS)));
        return new AuthResponse(token, profile(user));
    }

    private static String bearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing bearer token");
        }
        return authorizationHeader.substring("Bearer ".length()).trim();
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validateRegistration(String name, String email, String password) {
        if (name == null || name.trim().length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must contain at least 2 characters");
        }
        if (!email.contains("@") || email.length() < 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid email is required");
        }
        if (password == null || password.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 6 characters");
        }
    }

    private static String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encoded = digest.digest(("trendscope:" + password).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(encoded);
        } catch (Exception exception) {
            throw new IllegalStateException("Password hashing failed", exception);
        }
    }
}
