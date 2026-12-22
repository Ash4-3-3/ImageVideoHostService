package org.ashwin.saas_streamhost.config;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.filter.JwtAuthFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password4j.Argon2Password4jPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers.frameOptions(frame -> frame.disable()))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/image/view/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/stream/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/*/hls").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/*/hls/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/*/dash").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/*/dash/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/video/*/thumbnail").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/embed/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orgs/invites/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/social/callback/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/storage/objects").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/plans").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration
                .setAllowedOrigins(List.of("http://localhost:3000", "http://127.0.0.1:3000", "http://localhost:8080"));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        String idForEncode = "argon2";
        PasswordEncoder argon2 = new Argon2Password4jPasswordEncoder();
        PasswordEncoder bcrypt = new BCryptPasswordEncoder();

        DelegatingPasswordEncoder delegating = new DelegatingPasswordEncoder(
                idForEncode,
                Map.of(idForEncode, argon2, "bcrypt", bcrypt)
        );
        delegating.setDefaultPasswordEncoderForMatches(bcrypt);
        return delegating;
    }
}
