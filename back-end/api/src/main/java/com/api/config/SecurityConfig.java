package com.api.config;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.time.Instant;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)

                .formLogin(AbstractHttpConfigurer::disable)

                .httpBasic(AbstractHttpConfigurer::disable)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        // Public health checks
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/health",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness"
                        ).permitAll()

                        // Public authentication endpoint
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/github"
                        ).permitAll()

                        // Public OpenAPI specification and Swagger UI
                        .requestMatchers(
                                HttpMethod.GET,
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll()

                        // Protected monitoring endpoints
                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/info",
                                "/actuator/prometheus"
                        ).authenticated()

                        // Block other actuator endpoints
                        .requestMatchers(
                                "/actuator/**"
                        ).denyAll()

                        // Disable H2 console access
                        .requestMatchers(
                                "/h2-console/**"
                        ).denyAll()

                        // Protect application endpoints
                        .anyRequest().authenticated()
                )

                .headers(headers ->
                        headers.frameOptions(frame -> frame.deny())
                )

                .exceptionHandling(exception -> exception

                        .authenticationEntryPoint(
                                (request, response, error) ->
                                        writeError(
                                                response,
                                                401,
                                                "Unauthorized",
                                                "Authentication required or invalid credentials",
                                                request.getRequestURI()
                                        )
                        )

                        .accessDeniedHandler(
                                (request, response, error) ->
                                        writeError(
                                                response,
                                                403,
                                                "Forbidden",
                                                "Access denied",
                                                request.getRequestURI()
                                        )
                        )
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private void writeError(
            HttpServletResponse response,
            int status,
            String error,
            String message,
            String path
    ) throws IOException {

        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String safePath = path
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");

        response.getWriter().write("""
            {
                "timestamp": "%s",
                "status": %d,
                "error": "%s",
                "message": "%s",
                "path": "%s",
                "details": {}
            }
            """.formatted(
                Instant.now(),
                status,
                error,
                message,
                safePath
        ));
    }
}