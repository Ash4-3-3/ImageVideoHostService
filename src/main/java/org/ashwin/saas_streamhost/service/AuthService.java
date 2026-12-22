package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.ApiKeyRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.dto.AuthRequest;
import org.ashwin.saas_streamhost.dto.AuthResponse;
import org.ashwin.saas_streamhost.exception.QuotaExceededException;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.ApiKey;
import org.ashwin.saas_streamhost.model.PlanLimits;
import org.ashwin.saas_streamhost.model.User;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepo userRepo;
    private final ApiKeyRepo apiKeyRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public User register(AuthRequest request) {
        if (userRepo.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered: " + request.getEmail());
        }

        User user = new User();
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setName(request.getName());
        user.setRole(User.Role.USER);

        return userRepo.save(user);
    }

    @Transactional
    public AuthResponse login(AuthRequest request) {
        User user = userRepo.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        if (passwordEncoder.upgradeEncoding(user.getPassword())) {
            user.setPassword(passwordEncoder.encode(request.getPassword()));
            userRepo.save(user);
        }

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, user.getEmail(), user.getName(), user.getPlan());
    }

    @Transactional
    public ApiKey generateApiKey(User user, String keyName) {
        PlanLimits limits = PlanLimits.forPlan(user.getPlan());
        long activeCount = apiKeyRepo.countByUserIdAndActiveTrue(user.getId());
        if (limits.maxApiKeys() > 0 && activeCount >= limits.maxApiKeys()) {
            throw new QuotaExceededException("API keys", user.getPlan(), limits.maxApiKeys(), activeCount);
        }

        ApiKey apiKey = new ApiKey();
        apiKey.setName(keyName);
        apiKey.setUser(user);
        return apiKeyRepo.save(apiKey);
    }

    @Transactional(readOnly = true)
    public List<ApiKey> getApiKeys(User user) {
        return apiKeyRepo.findByUserId(user.getId());
    }

    @Transactional
    public void revokeApiKey(Long keyId, User user) {
        ApiKey apiKey = apiKeyRepo.findById(keyId)
                .orElseThrow(() -> new ResourceNotFoundException("ApiKey", keyId));

        if (!apiKey.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("You do not own this API key");
        }

        apiKey.setActive(false);
        apiKeyRepo.save(apiKey);
    }
}
