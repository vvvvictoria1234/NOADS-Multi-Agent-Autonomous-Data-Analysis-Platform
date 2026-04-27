package com.noads.security;

import com.noads.config.NoadsProperties;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * One-shot per-request filter that populates the SecurityContext.
 *
 * Two modes:
 *   1. single-user (MVP default): every request authenticates as user_id=1,
 *      no JWT required. JWT, if present, is still parsed for username.
 *   2. multi-user: JWT in `Authorization: Bearer ...` header (or
 *      `noads_token` cookie for SSE which can't carry custom headers).
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final NoadsProperties props;

    public JwtAuthFilter(JwtService jwt, NoadsProperties props) {
        this.jwt = jwt;
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            CurrentUser user = resolveUser(req);
            if (user != null) {
                var auth = new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }
        chain.doFilter(req, res);
    }

    /**
     * Re-run on ASYNC dispatch so SecurityContext gets repopulated on the
     * Tomcat worker that finishes the async response. /artifacts/{id}/content
     * streams a PathResource (async), and SSE endpoints under /internal use
     * StreamingResponseBody — both go through async dispatch on a different
     * thread than the original request, where the ThreadLocal SecurityContext
     * is empty. Without this override, AuthorizationFilter on that second
     * thread sees no Authentication and throws AccessDeniedException after
     * the response is already committed (which is what the stack trace shows).
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    private CurrentUser resolveUser(HttpServletRequest req) {
        String token = extractToken(req);
        Claims claims = jwt.parseOrNull(token);
        if (claims != null) {
            try {
                long uid = Long.parseLong(claims.getSubject());
                String name = claims.get("username", String.class);
                return new CurrentUser(uid, name == null ? "user-" + uid : name);
            } catch (NumberFormatException ignored) {
                // Fall through; will reach single-user check below.
            }
        }
        if (props.getSecurity().isSingleUser()) {
            // user_id=1 is created at startup by AuthBootstrap when single-user is on.
            return new CurrentUser(1L, props.getSecurity().getDefaultUsername());
        }
        return null;
    }

    private String extractToken(HttpServletRequest req) {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        // Cookie fallback for EventSource SSE consumers (frontend-pages §14.3).
        if (req.getCookies() != null) {
            for (var c : req.getCookies()) {
                if ("noads_token".equals(c.getName())) return c.getValue();
            }
        }
        return null;
    }
}
