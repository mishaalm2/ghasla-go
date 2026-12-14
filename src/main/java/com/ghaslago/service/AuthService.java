package com.ghaslago.service;

import com.ghaslago.config.AppProperties;
import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.*;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;

/** Registration, sign-in with second factor for staff, and sign-out. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder encoder;
    private final TotpService totp;
    private final LoginThrottle throttle;
    private final AppProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserRepository users, AuthSessionRepository sessions, PasswordEncoder encoder,
                       TotpService totp, LoginThrottle throttle, AppProperties props, Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
        this.totp = totp;
        this.throttle = throttle;
        this.props = props;
        this.clock = clock;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    /** Only customers may register; staff accounts are provisioned (FR-01). */
    @Transactional
    public UserView register(RegisterRequest r) {
        String email = r.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists.");
        }
        User user = users.save(new User(email, encoder.encode(r.password()), r.fullName().trim(),
                r.phone(), Role.CUSTOMER));
        return view(user);
    }

    @Transactional
    public LoginResponse login(LoginRequest r, String source) {
        String email = r.email().trim().toLowerCase();
        throttle.check(email, source);
        User user = users.findByEmailIgnoreCase(email).filter(User::isEnabled).orElse(null);
        // Always run one password check so that unknown emails take the same time.
        boolean passwordOk = encoder.matches(r.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !passwordOk) {
            throttle.failed(email, source);
            log.info("Failed sign-in from source={}", source);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Wrong email or password.");
        }
        if (user.getRole().requiresSecondFactor()) {
            if (r.totp() == null || r.totp().isBlank()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "TOTP_REQUIRED",
                        "Enter the code from your authenticator app.");
            }
            if (!totp.verify(user.getTotpSecret(), r.totp().trim(), clock.instant())) {
                throttle.failed(email, source);
                throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_TOTP", "Wrong authenticator code.");
            }
        }
        throttle.succeeded(email);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = clock.instant().plus(props.sessionTtl());
        sessions.save(new AuthSession(TokenHasher.sha256(token), user, expires));
        log.info("Sign-in: userId={} role={}", user.getId(), user.getRole());
        return new LoginResponse(token, expires, view(user));
    }

    @Transactional
    public void logout(AuthUser auth) {
        sessions.deleteByTokenHash(auth.tokenHash());
    }

    @Transactional(readOnly = true)
    public UserView me(AuthUser auth) {
        return view(users.findById(auth.id()).orElseThrow(ApiException::forbidden));
    }

    @Transactional
    public UserView updateProfile(AuthUser auth, ProfileRequest r) {
        User user = users.findById(auth.id()).orElseThrow(ApiException::forbidden);
        user.setFullName(r.fullName().trim());
        user.setPhone(r.phone());
        return view(user);
    }

    public static UserView view(User u) {
        return new UserView(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(),
                u.getProvider() == null ? null : u.getProvider().getName(), u.getDeletionRequestedAt() != null);
    }
}
