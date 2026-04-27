package com.noads.security;

/**
 * Lightweight principal injected per-request via SecurityContext.
 *
 * MVP single-user mode pre-populates this with user_id=1; multi-user mode
 * drives it from the JWT claims. Either way controllers/services depend on
 * this, not on raw JWT parsing — that layer is owned by JwtAuthFilter.
 */
public record CurrentUser(Long userId, String username) {
}
