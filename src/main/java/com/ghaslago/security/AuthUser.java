package com.ghaslago.security;

import com.ghaslago.domain.Role;

/** The authenticated principal attached to every protected request. */
public record AuthUser(Long id, Role role, String tokenHash) {
}
