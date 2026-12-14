package com.ghaslago.config;

import com.ghaslago.repository.AuthSessionRepository;
import com.ghaslago.security.TokenAuthFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.io.IOException;
import java.time.Clock;
import java.time.ZoneId;

/**
 * Role based authorization by URL (first line of defence). Ownership of individual records is
 * checked again inside each service (FR-01).
 */
@Configuration
public class SecurityConfig {

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Riyadh"));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    /** Sign-in is handled by AuthService; this disables Spring's generated default user. */
    @Bean
    UserDetailsService noDefaultUser() {
        return name -> {
            throw new UsernameNotFoundException(name);
        };
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AuthSessionRepository sessions, Clock clock) throws Exception {
        http
                // Tokens travel in the Authorization header, not in cookies, so CSRF does not apply.
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/providers/**",
                                "/api/meta", "/api/demo/**").permitAll()
                        .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/driver/**").hasRole("DRIVER")
                        .requestMatchers("/api/laundry/**").hasRole("LAUNDRY_STAFF")
                        .requestMatchers("/api/dispatch/**").hasRole("DISPATCHER")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .headers(h -> h
                        .contentSecurityPolicy(p -> p.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
                                        + "object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"))
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                write(res, 401, "UNAUTHENTICATED", "Your session has expired. Please sign in."))
                        .accessDeniedHandler((req, res, ex) ->
                                write(res, 403, "FORBIDDEN", "Your role is not allowed to do this.")))
                .addFilterBefore(new TokenAuthFilter(sessions, clock), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void write(HttpServletResponse res, int status, String code, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\",\"fields\":{}}");
    }
}
