package com.noads.security;

import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Static accessors for the request-scoped CurrentUser. Service code reaches
 * for this instead of calling SecurityContextHolder directly, so the auth
 * source can be swapped without touching every callsite.
 */
public final class SecurityUtils {

    private SecurityUtils() {}

    public static CurrentUser current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        Object principal = auth.getPrincipal();
        return principal instanceof CurrentUser cu ? cu : null;
    }

    public static Long currentUserId() {
        CurrentUser cu = current();
        if (cu == null) {
            throw new IllegalStateException("no authenticated user in context");
        }
        return cu.userId();
    }
}
