package com.noads.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Size(max = 64) String username,
            @Size(max = 128) String password
    ) {}

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 64) String username,
            @Size(max = 128) String password,
            @Size(max = 128) String displayName
    ) {}

    public record TokenResponse(
            String token,
            Long userId,
            String username,
            String displayName
    ) {}
}
