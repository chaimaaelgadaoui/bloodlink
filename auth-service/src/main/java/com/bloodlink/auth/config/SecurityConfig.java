package com.bloodlink.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // API REST + JWT : pas de cookie de session, donc pas besoin de CSRF
                .csrf(AbstractHttpConfigurer::disable)
                // On n'utilise ni le formulaire de login de Spring, ni le Basic Auth
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // Stateless : aucune session cote serveur, le JWT suffit
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/register", "/api/auth/login",
                                "/api/auth/verify-otp", "/api/auth/resend-otp",
                                "/api/auth/verify-email", "/api/auth/resend-verification").permitAll()
                        // 2FA par application : JWT verifie par la gateway, identite dans X-User-Id
                        .requestMatchers("/api/auth/2fa/**").permitAll()
                        // [SCRUM-251] Protegees par la gateway (JWT) + role ADMIN verifie dans AdminCentreController (403 sinon)
                        .requestMatchers("/api/admin/**").permitAll()
                        // [SCRUM-251] Publique : le centre active son compte avec le lien recu par e-mail (pas encore connecte)
                        .requestMatchers("/api/auth/activer-compte").permitAll()
                        // [RS256] cle publique des jetons (JWKS, RFC 7517) : publique, aucun secret
                        .requestMatchers("/api/auth/.well-known/jwks.json").permitAll()
                        // Supervision (healthchecks Docker et Prometheus) : sans token [SCRUM-95]
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                // Non authentifie -> 401 (et pas 403)
                .exceptionHandling(ex ->
                        ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));

        return http.build();
    }

    /** BCrypt : hachage lent + sel aleatoire, standard pour les mots de passe. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}