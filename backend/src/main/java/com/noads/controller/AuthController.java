package com.noads.controller;

import com.noads.config.NoadsProperties;
import com.noads.dto.AuthDtos.LoginRequest;
import com.noads.dto.AuthDtos.RegisterRequest;
import com.noads.dto.AuthDtos.TokenResponse;
import com.noads.entity.User;
import com.noads.exception.BadRequestException;
import com.noads.security.JwtService;
import com.noads.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * Login / register / default-login.
 *
 * MVP single-user mode (per plan §14 决策3 选项A) skips the registration
 * UI. The frontend hits /default-login on first load to obtain a token bound
 * to user_id=1 — see frontend-pages §11.3.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserService users;
    private final JwtService jwt;
    private final NoadsProperties props;

    public AuthController(UserService users, JwtService jwt, NoadsProperties props) {
        this.users = users;
        this.jwt = jwt;
        this.props = props;
    }

    @PostMapping("/register")
    public TokenResponse register(@Valid @RequestBody RegisterRequest body) {
        if (props.getSecurity().isSingleUser()) {
            throw new BadRequestException("single-user mode: registration disabled");
        }
        User u = users.register(body.username(), body.password(), body.displayName());
        return tokenFor(u);
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest body) {
        User u = users.login(body.username(), body.password());
        return tokenFor(u);
    }

    /** MVP frontend bootstrap. Returns the default user's token without checking credentials. */
    @PostMapping("/default-login")
    public TokenResponse defaultLogin() {
        if (!props.getSecurity().isSingleUser()) {
            throw new BadRequestException("default-login is only available in single-user mode");
        }
        User u = users.login(props.getSecurity().getDefaultUsername(), null);
        return tokenFor(u);
    }

    private TokenResponse tokenFor(User u) {
        return new TokenResponse(
                jwt.mint(u.getId(), u.getUsername()),
                u.getId(),
                u.getUsername(),
                u.getDisplayName()
        );
    }
}
