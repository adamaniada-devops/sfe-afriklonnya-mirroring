package com.afriklonnya.sfe.dev.backend.configs.securities;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(
    securedEnabled = true,
    jsr250Enabled = true,
    prePostEnabled = true
)
public class SecurityConfig {

    private final JwtRequestFilter jwtRequestFilter;
    private final PublicConfig publicConfig;
    private final CustomAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(JwtRequestFilter jwtRequestFilter,
                         PublicConfig publicConfig,
                         CustomAuthenticationEntryPoint authenticationEntryPoint,
                         CustomAccessDeniedHandler accessDeniedHandler) {
        this.jwtRequestFilter = jwtRequestFilter;
        this.publicConfig = publicConfig;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .authorizeHttpRequests(auth -> {
                // 1. Enregistrer toutes les routes publiques (incluant /actuator/health)
                configurePublicPaths(auth);
                
                // 2. Autoriser toutes les requêtes GET vers des routes non-API (frontend)
                //    Utilisation d'un matcher personnalisé pour restreindre à GET et exclure les préfixes API.
                auth.requestMatchers(request -> {
                    String path = request.getRequestURI();
                    return "GET".equals(request.getMethod()) &&
                        !path.startsWith("/v") &&
                        !path.startsWith("/api-") &&
                        !path.startsWith("/actuator") &&
                        !path.startsWith("/swagger") &&
                        !path.startsWith("/webjars") &&
                        !path.startsWith("/error");
                }).permitAll();
                
                // 3. Proteger tout le reste d'Actuator pour l'ADMIN uniquement
                auth.requestMatchers("/actuator/**").hasRole("ADMIN");

                // 3bis. Configuration de la base : statut public, modification réservée à l'ADMIN
                auth.requestMatchers(org.springframework.http.HttpMethod.GET, "/v1/setup/status").permitAll();
                auth.requestMatchers("/v1/setup/**").hasRole("ADMIN");

                // 4. Toutes les autres requetes nécessitent une authentification
                auth.anyRequest().authenticated();
            });

        // Placer le filtre JWT avant UsernamePasswordAuthenticationFilter
        http.addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private void configurePublicPaths(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        for (PublicConfig.PublicPath pp : publicConfig.getAllPublicPaths()) {
            if (pp.httpMethod() == null) {
                auth.requestMatchers(pp.path()).permitAll();
            } else {
                auth.requestMatchers(pp.httpMethod(), pp.path()).permitAll();
            }
        }
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Authorization", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
