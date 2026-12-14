package com.ghaslago.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Typed configuration under the {@code ghasla.*} prefix.
 *
 * @param dataKey          Base64 AES-256 key used to encrypt addresses, phone numbers,
 *                         return codes and authenticator secrets at rest. In production it
 *                         must come from the environment (GHASLA_DATA_KEY), never from the repo.
 * @param sessionTtl       lifetime of a sign-in session; expired sessions return 401.
 * @param pilotCity        the only city accepted for pickup addresses.
 * @param pilotDistricts   districts inside the configured Jeddah pilot zone.
 * @param maxCodeAttempts  failed return-code attempts allowed per order before lock (NFR-02).
 * @param addressRetentionDays days after an order closes before its door address is purged (A5).
 * @param partnerEmail     address shown to laundries that want to join the platform.
 * @param demo             demo helpers for the classroom demo (seed data, TOTP helper).
 */
@ConfigurationProperties(prefix = "ghasla")
public record AppProperties(
        String dataKey,
        Duration sessionTtl,
        String pilotCity,
        List<String> pilotDistricts,
        int maxCodeAttempts,
        int addressRetentionDays,
        Demo demo,
        String partnerEmail) {

    public AppProperties {
        if (sessionTtl == null) sessionTtl = Duration.ofHours(12);
        if (pilotCity == null) pilotCity = "Jeddah";
        if (pilotDistricts == null) pilotDistricts = List.of();
        if (maxCodeAttempts <= 0) maxCodeAttempts = 5;
        if (addressRetentionDays <= 0) addressRetentionDays = 90;
        if (demo == null) demo = new Demo(false, false);
        if (partnerEmail == null || partnerEmail.isBlank()) partnerEmail = "partners@ghaslago.test";
    }

    /**
     * @param seed     create demo providers, slots and accounts on startup.
     * @param showTotp expose current authenticator codes of demo staff accounts on the
     *                 sign-in page. Never enable in production.
     */
    public record Demo(boolean seed, boolean showTotp) {
    }
}
