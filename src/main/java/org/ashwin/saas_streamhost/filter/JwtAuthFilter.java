package org.ashwin.saas_streamhost.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.ApiKeyRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.model.ApiKey;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.JwtService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepo userRepo;
    private final ApiKeyRepo apiKeyRepo;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Skip if already authenticated
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        // Try JWT token first (Authorization: Bearer <token>)
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            if (jwtService.isTokenValid(token)) {
                String email = jwtService.extractEmail(token);
                Optional<User> userOpt = userRepo.findByEmail(email);
                if (userOpt.isPresent()) {
                    setAuthentication(userOpt.get());
                }
            }
        }

        // Try API Key (X-API-Key: <key>)
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String apiKeyHeader = request.getHeader("X-API-Key");
            if (apiKeyHeader != null && !apiKeyHeader.isEmpty()) {
                Optional<ApiKey> apiKeyOpt = apiKeyRepo.findByKeyValueAndActiveTrue(apiKeyHeader);
                if (apiKeyOpt.isPresent()) {
                    setAuthentication(apiKeyOpt.get().getUser());
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private void setAuthentication(User user) {
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        SecurityContextHolder.getContext().setAuthentication(authToken);
    }
}
