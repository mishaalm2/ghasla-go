package com.ghaslago.config;

import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.TotpService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Demo data: two partner laundries, the Ghasla Go facility, staff accounts and pickup windows. */
@Component
@ConditionalOnProperty(name = "ghasla.demo.seed", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private final ProviderRepository providers;
    private final UserRepository users;
    private final PickupSlotRepository slots;
    private final PasswordEncoder encoder;
    private final TotpService totp;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final String password;

    public DataSeeder(ProviderRepository providers, UserRepository users, PickupSlotRepository slots,
                      PasswordEncoder encoder, TotpService totp, Clock clock, PlatformTransactionManager txm,
                      @Value("${ghasla.demo.password}") String password) {
        this.providers = providers;
        this.users = users;
        this.slots = slots;
        this.encoder = encoder;
        this.totp = totp;
        this.clock = clock;
        this.tx = new TransactionTemplate(txm);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(s -> {
            if (providers.count() == 0) seedAccounts();
        });
        topUpSlots();
    }

    private void seedAccounts() {
        Provider partner = providers.save(new Provider("Al Rawdah Clean", ProviderType.PARTNER,
                "Wash, dry and fold", "Neighbourhood laundry with gentle detergents.", 5,
                new BigDecimal("35.00"), 48, "Al Rawdah St, Al Rawdah",
                21.570000, 39.156000, "8,11,14"));
        Provider second = providers.save(new Provider("Al Safa Laundry", ProviderType.PARTNER,
                "Wash, dry and fold", "Family run shop, evening pickups.", 3,
                new BigDecimal("30.00"), 72, "Umm Al Qura St, Al Safa",
                21.581000, 39.209000, "17,19,21"));
        Provider own = providers.save(new Provider("Ghasla Go Laundry", ProviderType.IN_HOUSE,
                "Wash, dry and fold", "Our own facility with the fastest turnaround.", 8,
                new BigDecimal("42.00"), 24, "Prince Sultan Rd, Al Zahra",
                21.590000, 39.135000, "7,10,13,16,18,20"));

        user("faisal", "Faisal Alharbi", Role.CUSTOMER, null);
        user("sara", "Sara Alghamdi", Role.CUSTOMER, null);
        user("dispatch", "Dana Dispatcher", Role.DISPATCHER, null);
        user("driver1", "Omar Driver", Role.DRIVER, null);
        user("driver2", "Yousef Driver", Role.DRIVER, null);
        user("rawdah", "Rawdah Staff", Role.LAUNDRY_STAFF, partner);
        user("safa", "Safa Staff", Role.LAUNDRY_STAFF, second);
        user("facility", "Facility Staff", Role.LAUNDRY_STAFF, own);
    }

    private void user(String name, String fullName, Role role, Provider provider) {
        User u = new User(name + "@ghaslago.test", encoder.encode(password), fullName, "0500000000", role);
        u.setProvider(provider);
        if (role.requiresSecondFactor()) u.setTotpSecret(totp.newSecret());
        users.save(u);
    }

    /** Keeps pickup windows available for the next seven days. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Riyadh")
    public void topUpSlots() {
        tx.executeWithoutResult(s -> {
            LocalDate today = LocalDate.now(clock);
            for (Provider p : providers.findByActiveTrueOrderByTypeAscNameAsc()) {
                for (int day = 0; day <= 7; day++) {
                    for (String text : p.getPickupHours().split(",")) {
                        int hour = Integer.parseInt(text.trim());
                        LocalDateTime start = today.plusDays(day).atTime(hour, 0);
                        if (start.isAfter(LocalDateTime.now(clock))
                                && !slots.existsByProviderIdAndStartsAt(p.getId(), start)) {
                            slots.save(new PickupSlot(p, start, start.plusHours(2), 4));
                        }
                    }
                }
            }
        });
    }
}
