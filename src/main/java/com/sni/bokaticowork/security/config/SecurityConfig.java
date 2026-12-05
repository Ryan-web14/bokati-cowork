package com.sni.bokaticowork.security.config;

import com.sni.bokaticowork.core.utils.path.ApiPath;
import com.sni.bokaticowork.security.authorization.AdminApiAuthorizationManager;
import com.sni.bokaticowork.security.authorization.ClientPortalAuthorizationManager;
import com.sni.bokaticowork.security.filter.JWTFilter;
import com.sni.bokaticowork.security.ratelimit.RateLimitingFilter;
import com.sni.bokaticowork.security.service.user.CustomUserDetailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@EnableWebSecurity
@EnableMethodSecurity
@Configuration
public class SecurityConfig {

    private final CustomUserDetailService userDetailService;
    private final PasswordEncoder passwordEncoder;
    private final JWTFilter jwtFilter;
    private final RateLimitingFilter rateLimitingFilter;
    private final com.sni.bokaticowork.security.threat.IpBlockFilter ipBlockFilter;
    private final AdminApiAuthorizationManager adminApiAuthorizationManager;
    private final ClientPortalAuthorizationManager clientPortalAuthorizationManager;
    private final ObjectMapper objectMapper;

    @Value("${app.documents.public-preview-enabled:false}")
    private boolean publicDocumentPreviewEnabled;

    @Value("${app.security.cors.allowed-origins:*}")
    private String corsAllowedOrigins;

    private com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents;

    /** Lot A2 : evenements de securite (facultatif dans les tests). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSecurityEvents(com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                // Safe, app-wide security headers. A strict Content-Security-Policy is applied
                // per-page on the server-rendered password-reset pages (see PasswordResetFormController)
                // rather than globally, so it does not break API/Swagger responses.
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)))
                .authorizeHttpRequests(auth -> {
                        auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                        // Le renvoi interne vers /error apres une erreur ne porte plus d'authentification
                        // (API sans session) : refuse, il transformait toute erreur, 404 ou 500 compris,
                        // en 401 « Authentication is required ». La reponse d'erreur de Spring n'expose
                        // ni message ni trace ; seul le vrai statut revient au client.
                        auth.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll();
                        // Token-gated, view-only document preview reachable without a bearer so
                        // browsers can load images directly (<img src>). The endpoint itself
                        // requires a valid signed ?token= (see /preview-token); plain /preview and
                        // /download stay authenticated. Toggle off with
                        // app.documents.public-preview-enabled=false.
                        if (publicDocumentPreviewEnabled) {
                            auth.requestMatchers(HttpMethod.GET, ApiPath.V1 + "/documents/*/signed-preview").permitAll();
                        }
                        // Une seule liste, partagee avec JWTFilter · voir PublicPaths.
                        auth.requestMatchers(PublicPaths.patterns()).permitAll();
                        auth.requestMatchers(HttpMethod.GET, PublicPaths.readPatterns()).permitAll();
                        auth.requestMatchers(ApiPath.V1 + "/client/**").access(clientPortalAuthorizationManager);
                        // Alias of the client KYC endpoints for the portal frontend.
                        auth.requestMatchers(ApiPath.V1 + "/portal/kyc", ApiPath.V1 + "/portal/kyc/**").access(clientPortalAuthorizationManager);
                        // Read-only document-type upload config (allowed formats, max size, sides) is
                        // needed by clients to upload KYC documents; harmless to any authenticated user.
                        auth.requestMatchers(HttpMethod.GET, ApiPath.V1 + "/document-types/*/upload-config").authenticated();
                        // Identite et fin de session · accessibles a tout compte authentifie.
                        // Ces chemins ne correspondent a aucune regle de AdminApiAuthorizationManager
                        // et retombaient donc sur le repli ADMIN:ACCESS : un compte prive de cette
                        // permission ne pouvait meme plus consulter ses propres droits, ce qui rend
                        // un incident d'habilitation indiagnosticable par l'utilisateur lui-meme.
                        auth.requestMatchers(ApiPath.V1 + "/auth/me", ApiPath.V1 + "/auth/logout", ApiPath.V1 + "/auth/password/change").authenticated();
                        auth.requestMatchers(ApiPath.V1 + "/**").access(adminApiAuthorizationManager);
                        auth.anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            Map<String, Object> body = new LinkedHashMap<>();
                            body.put("status", 401);
                            body.put("error", "Unauthorized");
                            body.put("message", "Authentication is required to access this resource.");
                            body.put("path", request.getRequestURI());
                            objectMapper.writeValue(response.getOutputStream(), body);
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            if (securityEvents != null) {
                                securityEvents.accessDenied(request, "ROUTE");
                            }
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            Map<String, Object> body = new LinkedHashMap<>();
                            body.put("status", 403);
                            body.put("error", "Forbidden");
                            body.put("message", "You do not have permission to access this resource.");
                            body.put("path", request.getRequestURI());
                            // Nommer la permission exigee : sans elle, un 403 en production est
                            // indiscernable entre un droit reellement absent et une permission mal
                            // resolue par le mapping de chemins. Seul le nom de la permission est
                            // expose, jamais les autorites du compte (journalisees cote serveur).
                            Object requiredPermission =
                                    request.getAttribute(AdminApiAuthorizationManager.REQUIRED_PERMISSION_ATTRIBUTE);
                            if (requiredPermission != null) {
                                body.put("requiredPermission", requiredPermission);
                            }
                            objectMapper.writeValue(response.getOutputStream(), body);
                        }))
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(ipBlockFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitingFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        return corsSource(corsAllowedOrigins);
    }

    /**
     * L'API se passe de cookies, sauf {@code /ws} · le client SockJS envoie ses requetes avec les
     * identifiants, et le navigateur rejette toute reponse qui ne les autorise pas. Cette regle
     * passe avant celle de SockJS, qui ne double pas un en-tete deja pose.
     */
    static CorsConfigurationSource corsSource(String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(CorsOrigins.parse(allowedOrigins));
        config.setAllowedMethods(List.of("*"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("*"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        CorsConfiguration webSocket = new CorsConfiguration(config);
        webSocket.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/ws/**", webSocket);
        source.registerCorsConfiguration("/**", config);
        // Pages servies par le serveur lui-meme (reinitialisation du mot de passe, creation du
        // super-administrateur) : leur formulaire poste vers la meme adresse. Avec leur politique
        // de referent no-referrer, le navigateur envoie « Origin: null », que CORS refusait
        // (« Invalid CORS request »). Ce ne sont pas des appels d'une autre origine : CORS ne s'y
        // applique pas, le formulaire est protege par son jeton CSRF a double cookie.
        return request -> serverRenderedForm(request.getRequestURI()) ? null : source.getCorsConfiguration(request);
    }

    static boolean serverRenderedForm(String uri) {
        return uri != null && (uri.contains("/auth/password-reset/form") || uri.contains("/auth/super-admin-setup/form"));
    }

    @Bean
    public AuthenticationManager authenticationManger() throws AuthenticationException {
        return new ProviderManager(daoAuthenticationProvider());
    }

    private DaoAuthenticationProvider daoAuthenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }
}
