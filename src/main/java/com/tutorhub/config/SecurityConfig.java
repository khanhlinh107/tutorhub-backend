package com.tutorhub.config;

import com.tutorhub.auth.service.JwtService;
import com.tutorhub.common.exception.ApiError;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.organization.service.AccessService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless JWT security. Every endpoint must be listed here with the roles that may call it;
 * anything not listed under /api is denied, so a new endpoint can never be open by accident.
 * Object-level checks (same organization, assigned class, own child) happen in the services.
 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/api/health",
            "/api/public/**",
            // The signature of a notification takes the place of a login
            "/api/webhooks/**",
            "/actuator/health/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/h2-console/**",
            "/error"
    };

    /** The website only runs its own files. Not sent in development, where Swagger UI needs inline scripts. */
    private static final String WEBSITE_POLICY = "default-src 'self'; img-src 'self' data: blob:; object-src 'none'; "
            + "base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper mapper, JwtService jwt,
            AccessService access, @Value("${app.web-dir:}") String webDir) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> {
                    h.frameOptions(f -> f.sameOrigin()); // allow H2 console frames in dev
                    if (!webDir.isEmpty()) {
                        h.contentSecurityPolicy(c -> c.policyDirectives(WEBSITE_POLICY));
                    }
                })
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers("/api/auth/switch-organization", "/api/users/me").authenticated()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/organization/**", "/api/teachers/**", "/api/rooms/**",
                                "/api/registrations/**", "/api/fee-policies", "/api/invoices/**", "/api/payments/**",
                                "/api/payment-integration/**")
                        .hasRole("OWNER")
                        .requestMatchers(HttpMethod.GET, "/api/students", "/api/students/*",
                                "/api/students/*/lessons", "/api/students/*/attendance",
                                "/api/students/*/assignments/**", "/api/students/*/materials", "/api/files/**")
                        .hasAnyRole("OWNER", "TEACHER", "PARENT", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/files").hasAnyRole("OWNER", "TEACHER", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/assignments/*/submissions").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/classes", "/api/classes/*", "/api/classes/*/enrollments")
                        .hasAnyRole("OWNER", "TEACHER")
                        .requestMatchers("/api/classes/*/schedules", "/api/classes/*/schedule-options",
                                "/api/classes/*/sessions", "/api/classes/*/attendance", "/api/schedules/**",
                                "/api/sessions/**", "/api/classes/*/assignments", "/api/assignments/**",
                                "/api/submissions/**", "/api/classes/*/materials", "/api/materials/**")
                        .hasAnyRole("OWNER", "TEACHER")
                        .requestMatchers("/api/students/**", "/api/guardians/**", "/api/classes/**").hasRole("OWNER")
                        .requestMatchers("/api/**", "/actuator/**").denyAll()
                        // Everything else is the website, see WebsiteConfig
                        .requestMatchers(HttpMethod.GET).permitAll()
                        .requestMatchers(HttpMethod.HEAD).permitAll()
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwt, access), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> {
                            if (req.getAttribute(JwtAuthenticationFilter.DENIAL_ATTRIBUTE) instanceof ApiException denial) {
                                write(res, mapper, denial.getStatus(), denial.getCode(), denial.getMessage(),
                                        req.getRequestURI());
                            } else {
                                write(res, mapper, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required",
                                        req.getRequestURI());
                            }
                        })
                        .accessDeniedHandler((req, res, ex) -> write(res, mapper, HttpStatus.FORBIDDEN, "FORBIDDEN",
                                "Access denied", req.getRequestURI())));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void write(HttpServletResponse res, JsonMapper mapper, HttpStatus status, String code,
            String message, String path) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), ApiError.of(status.value(), code, message, path));
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
