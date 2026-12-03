package sn.oas.facturation.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import sn.oas.facturation.features.activityLog.service.ActivityLogService;
import sn.oas.facturation.features.activityLog.web.ActivityLogFilter;
import sn.oas.facturation.features.connectionHistory.service.ConnectionHistoryService;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class WebSecurityConfig {

    private final AuthTokenFilter authTokenFilter;
    private final AuthEntryPointJwt unauthorizedHandler;
    private final ActivityLogService activityLogService;
    private final ConnectionHistoryService connectionHistoryService;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;
    // private String[] allowedOrigins;

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Authorization", "Content-Type", "X-Garage-ID", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorizedHandler))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/api/auth/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/actuator/**",
                                "/error",
                                "/api/blog",
                                "/api/blog/**",
                                "/api/partenaires",
                                "/api/partenaires/**",
                                "/api/fournisseurs",
                                "/api/fournisseurs/**",
                                "/ws/**",
                                "/ws-raw/**")
                        .permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/marketplace/produits", "/api/marketplace/produits/**")
                        .permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/admin/garages", "/api/admin/garages/**")
                        .hasAnyAuthority("ROLE_SUPER_AGENT", "SUPER_AGENT", "CLIENT", "ROLE_CLIENT")
                        .requestMatchers("/api/admin/users/**")
                        .hasAnyAuthority("ROLE_SUPER_AGENT", "SUPER_AGENT", "ROLE_MASTER", "MASTER")
                        .requestMatchers("/api/admin/**")
                        .hasAnyAuthority("ROLE_SUPER_AGENT", "SUPER_AGENT", "ROLE_MASTER", "MASTER",
                                "ROLE_CHEF_ATELIER", "CHEF_ATELIER", "ROLE_AGENT_MAGASIN", "AGENT_MAGASIN",
                                "ROLE_AGENT", "AGENT", "CLIENT", "ROLE_CLIENT")
                        .requestMatchers("/api/technicien/**")
                        .hasAnyAuthority("ROLE_TECHNICIEN", "TECHNICIEN")
                        .requestMatchers("/api/client-portal/**")
                        .hasAnyAuthority("CLIENT", "ROLE_CLIENT")
                        .requestMatchers("/api/ordres-reparation/me")
                        .hasAnyAuthority("CLIENT", "ROLE_CLIENT")
                        .requestMatchers("/api/proformas/email-decision/**")
                        .permitAll()
                        .requestMatchers("/api/factures/me", "/api/factures/me/**",
                                "/api/proformas/me", "/api/proformas/me/**",
                                "/api/recus/me", "/api/recus/me/**",
                                "/api/proformas/*/client-valider", "/api/proformas/*/client-refuser",
                                "/api/devis-previsionnels/me", "/api/devis-previsionnels/me/**",
                                "/api/devis-previsionnels/*/client-accepter", "/api/devis-previsionnels/*/client-refuser")
                        .hasAnyAuthority("CLIENT", "ROLE_CLIENT")
                        .requestMatchers("/api/factures", "/api/factures/**",
                                "/api/proformas", "/api/proformas/**",
                                "/api/recus", "/api/recus/**",
                                "/api/avoirs-ht", "/api/avoirs-ht/**",
                                "/api/avoirs-ttc", "/api/avoirs-ttc/**",
                                "/api/devis-previsionnels", "/api/devis-previsionnels/**")
                        .hasAnyAuthority("ROLE_AGENT", "AGENT", "ROLE_SUPER_AGENT", "SUPER_AGENT",
                                "ROLE_MASTER", "MASTER", "ROLE_CHEF_ATELIER", "CHEF_ATELIER",
                                "ROLE_AGENT_MAGASIN", "AGENT_MAGASIN")
                        .requestMatchers("/api/ordres-reparation", "/api/ordres-reparation/**")
                        .hasAnyAuthority("ROLE_AGENT", "AGENT", "ROLE_SUPER_AGENT", "SUPER_AGENT", "ROLE_MASTER", "MASTER",
                                "ROLE_CHEF_ATELIER", "CHEF_ATELIER")

                        .anyRequest().authenticated());

        http.addFilterBefore(
                authTokenFilter,
                UsernamePasswordAuthenticationFilter.class);
        // Journal d'activité : après le filtre JWT pour connaître l'utilisateur.
        http.addFilterAfter(
                new ActivityLogFilter(activityLogService, connectionHistoryService),
                AuthTokenFilter.class);

        return http.build();
    }
}
