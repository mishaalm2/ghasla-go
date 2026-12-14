package com.ghaslago.web;

import com.ghaslago.domain.Role;
import com.ghaslago.domain.User;
import com.ghaslago.repository.UserRepository;
import com.ghaslago.security.TotpService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.List;

/**
 * Classroom demo helper: lists the seeded accounts with their current authenticator codes.
 * Exists only when ghasla.demo.show-totp=true; never enable it outside a local demo.
 */
@RestController
@RequestMapping("/api/demo")
@ConditionalOnProperty(name = "ghasla.demo.show-totp", havingValue = "true")
public class DemoController {

    public record DemoAccount(String email, String name, Role role, String provider, String code) {
    }

    private final UserRepository users;
    private final TotpService totp;
    private final Clock clock;

    public DemoController(UserRepository users, TotpService totp, Clock clock) {
        this.users = users;
        this.totp = totp;
        this.clock = clock;
    }

    @GetMapping("/accounts")
    @Transactional(readOnly = true)
    public List<DemoAccount> accounts() {
        return users.findAll().stream()
                .filter(u -> u.getEmail().endsWith("@ghaslago.test"))
                .map(this::account)
                .toList();
    }

    private DemoAccount account(User u) {
        String code = u.getTotpSecret() == null ? null : totp.codeAt(u.getTotpSecret(), clock.instant());
        return new DemoAccount(u.getEmail(), u.getFullName(), u.getRole(),
                u.getProvider() == null ? null : u.getProvider().getName(), code);
    }
}
