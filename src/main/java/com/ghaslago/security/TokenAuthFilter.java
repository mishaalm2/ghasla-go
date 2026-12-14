package com.ghaslago.security;

import com.ghaslago.domain.AuthSession;
import com.ghaslago.repository.AuthSessionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.List;

/** Turns a valid "Authorization: Bearer token" header into an authenticated user. */
public class TokenAuthFilter extends OncePerRequestFilter {

    private final AuthSessionRepository sessions;
    private final Clock clock;

    public TokenAuthFilter(AuthSessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String hash = TokenHasher.sha256(header.substring(7).trim());
            AuthSession session = sessions.findByTokenHash(hash).orElse(null);
            if (session != null && session.getExpiresAt().isAfter(clock.instant()) && session.getUser().isEnabled()) {
                AuthUser principal = new AuthUser(session.getUser().getId(), session.getUser().getRole(), hash);
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()))));
            }
        }
        chain.doFilter(request, response);
    }
}
