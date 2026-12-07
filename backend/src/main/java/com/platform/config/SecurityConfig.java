package com.platform.config;

import com.platform.shared.security.JwtAuthenticationFilter;
import com.platform.shared.security.RestSecurityErrorHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;
    private final RestSecurityErrorHandler securityErrorHandler;

    @Value("${platform.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/api/auth/**",
                    "/api/contact",
                    "/api/contact/topics",
                    "/api/plans",
                    // Catálogo de simulados (metadados só — sem gabarito): visível a visitantes
                    // sem login. Iniciar tentativa (POST /api/exams/{id}/attempts) é subpath e
                    // continua autenticado.
                    "/api/exams",
                    // Placar das dinâmicas de desafios: visível a visitantes (sem a linha "você").
                    // Participar das dinâmicas que alimentam o ranking continua exigindo conta.
                    "/api/ranking/**",
                    "/api/exam-types",
                    "/api/sections",
                    // Controle de versão do app mobile (force update): chamado na abertura, antes do login.
                    "/api/app/version",
                    // Liga-desliga/frequência dos anúncios (a landing pública também exibe anúncio).
                    "/api/ads/config",
                    "/api/billing/webhook",
                    "/api/billing/webhook/**",
                    "/api/users/me/email-change-confirm",
                    "/api/roleta/config",
                    "/api/public/**",
                    // Eventos de uso (Inteligência, Camada 2): visitantes também contam para o funil
                    // antes do cadastro. Com token válido o evento é ligado à conta; catálogo fechado.
                    "/api/events",
                    "/v3/api-docs/**",
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/actuator/health",
                    "/actuator/info",
                    // Scrape do Prometheus (stack de observabilidade). Em produção,
                    // restringir na borda/rede interna — ver docs/OBSERVABILIDADE.md.
                    "/actuator/prometheus"
                ).permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .headers(headers -> headers
                .contentTypeOptions(ct -> {})
                .frameOptions(frame -> frame.deny())
                .httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31536000)
                )
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
                )
                .contentSecurityPolicy(csp -> csp
                    // API serve JSON; a CSP da SPA fica no Cloudflare Pages (_headers). Estas diretivas
                    // endurecem as respostas do backend (erros, swagger em dev) contra injeção/base-tag/forms.
                    .policyDirectives(
                        "default-src 'self'; frame-ancestors 'none'; object-src 'none'; "
                        + "base-uri 'self'; form-action 'self'")
                )
                .permissionsPolicyHeader(permissions -> permissions
                    // Desabilita APIs de dispositivo que o backend nunca usa.
                    .policy("geolocation=(), camera=(), microphone=(), payment=(), usb=(), "
                        + "magnetometer=(), gyroscope=(), accelerometer=()")
                )
                .crossOriginOpenerPolicy(coop -> coop
                    .policy(CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN_ALLOW_POPUPS)
                )
            )
            // 401 para não autenticado (token ausente/expirado) e 403 só para falta de permissão.
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(securityErrorHandler)
                .accessDeniedHandler(securityErrorHandler)
            )
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        // "cf-turnstile-response": header do widget Cloudflare Turnstile enviado pelo front nos fluxos de
        // auth (cadastro/login/reset). Sem ele na allowlist, o preflight CORS bloqueia a requisição quando o
        // Turnstile está ligado no front → "Erro ao criar conta"/login falha no navegador.
        // "X-Accepts-Encrypted-Payload": enviado pelo payload-decryption.interceptor.ts em TODA requisição
        // (ver EncryptedResponseBodyAdvice). Mesmo bug de novo: sem ele aqui, o preflight derruba TODAS as
        // chamadas da API pelo navegador — não só as de conteúdo cifrado — porque o interceptor roda global.
        config.setAllowedHeaders(List.of(
            "Authorization", "Content-Type", "X-Requested-With", "cf-turnstile-response",
            "X-Accepts-Encrypted-Payload"
        ));
        config.setExposedHeaders(List.of("Authorization"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
