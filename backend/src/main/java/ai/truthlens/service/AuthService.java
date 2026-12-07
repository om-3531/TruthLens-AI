package ai.truthlens.service;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.dto.AuthDtos.*;
import ai.truthlens.entity.DomainEnums.RoleName;
import ai.truthlens.entity.RefreshToken;
import ai.truthlens.entity.Role;
import ai.truthlens.entity.User;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.repository.RefreshTokenRepository;
import ai.truthlens.repository.RoleRepository;
import ai.truthlens.repository.UserRepository;
import ai.truthlens.security.JwtService;
import ai.truthlens.security.UserPrincipal;
import ai.truthlens.util.TextNormalizer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final TruthLensProperties properties;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            TruthLensProperties properties
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.properties = properties;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, HttpServletRequest httpRequest) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw DomainExceptions.conflict("Username is already taken");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw DomainExceptions.conflict("Email is already registered");
        }

        Role userRole = roleRepository.findByName(RoleName.ROLE_USER.name())
                .orElseThrow(() -> new IllegalStateException("Default ROLE_USER missing from database"));

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPreferredLanguage(request.preferredLanguage() != null ? request.preferredLanguage() : "en");
        user.setRoles(Set.of(userRole));
        user.setLastLoginAt(Instant.now());

        User saved = userRepository.save(user);
        return issueTokens(saved, httpRequest);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.usernameOrEmail().trim(), request.password())
        );
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> DomainExceptions.unauthorized("User account not found"));

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        return issueTokens(user, httpRequest);
    }

    @Transactional(noRollbackFor = ai.truthlens.exception.TruthLensException.class)
    public AuthResponse refresh(RefreshTokenRequest request, HttpServletRequest httpRequest) {
        String tokenHash = TextNormalizer.sha256Hex(request.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> DomainExceptions.unauthorized("Invalid refresh token"));

        if (existing.isRevoked()) {
            // Possible token theft/reuse: revoke all active sessions for this user
            refreshTokenRepository.revokeAllActiveForUser(existing.getUser().getId());
            throw DomainExceptions.unauthorized("Refresh token was already used or revoked");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw DomainExceptions.unauthorized("Refresh token has expired");
        }

        User user = existing.getUser();
        if (!user.isEnabled() || user.isLocked()) {
            throw DomainExceptions.forbidden("Account is disabled or locked");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        return issueTokens(user, httpRequest);
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        String tokenHash = TextNormalizer.sha256Hex(request.refreshToken());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("User not found"));
        return toSummary(user);
    }

    @Transactional
    public UserSummaryDto updateProfile(Long userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("User not found"));
        user.setFullName(request.fullName().trim());
        user.setPreferredLanguage(request.preferredLanguage());
        return toSummary(userRepository.save(user));
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw DomainExceptions.badRequest("Current password is incorrect");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw DomainExceptions.badRequest("New password must differ from current password");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllActiveForUser(userId);
    }

    private AuthResponse issueTokens(User user, HttpServletRequest httpRequest) {
        UserPrincipal principal = new UserPrincipal(user);
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefreshToken = generateOpaqueToken();

        RefreshToken tokenEntity = new RefreshToken();
        tokenEntity.setUser(user);
        tokenEntity.setTokenHash(TextNormalizer.sha256Hex(rawRefreshToken));
        tokenEntity.setExpiresAt(Instant.now().plusMillis(properties.security().jwt().refreshExpirationMs()));
        tokenEntity.setIpAddress(extractClientIp(httpRequest));
        tokenEntity.setUserAgent(truncateUserAgent(httpRequest));
        refreshTokenRepository.save(tokenEntity);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                properties.security().jwt().accessExpirationMs(),
                toSummary(user)
        );
    }

    private UserSummaryDto toSummary(User user) {
        Set<String> roleNames = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toUnmodifiableSet());
        return new UserSummaryDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getPreferredLanguage(),
                roleNames,
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String extractClientIp(HttpServletRequest request) {
        return request != null ? request.getRemoteAddr() : null;
    }

    private String truncateUserAgent(HttpServletRequest request) {
        if (request == null) return null;
        String ua = request.getHeader("User-Agent");
        if (ua == null) return null;
        return ua.length() > 512 ? ua.substring(0, 512) : ua;
    }
}
