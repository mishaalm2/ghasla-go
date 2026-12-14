package com.ghaslago.service.validation;

import com.ghaslago.config.AppProperties;
import com.ghaslago.web.ApiException;
import org.springframework.stereotype.Component;

/**
 * Pickup address rule (Assignment 3, B1): street and building number inside the configured
 * Jeddah pilot zone. The pilot zone is a configured list of districts; a geocoding service
 * could replace this check later without changing callers.
 */
@Component
public class AddressPolicy {

    private final AppProperties props;

    public AddressPolicy(AppProperties props) {
        this.props = props;
    }

    /** Returns the canonical district name or rejects the address. */
    public String requireInPilotZone(String city, String district, String street) {
        if (!props.pilotCity().equalsIgnoreCase(city.trim())) {
            throw ApiException.badRequest("OUTSIDE_ZONE", "We only serve the " + props.pilotCity() + " pilot zone.");
        }
        if (street.codePoints().noneMatch(Character::isLetter)) {
            throw ApiException.badRequest("BAD_STREET", "Enter the street name.");
        }
        return props.pilotDistricts().stream()
                .filter(d -> d.equalsIgnoreCase(district.trim()))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("OUTSIDE_ZONE",
                        "This district is outside the pilot zone."));
    }
}
