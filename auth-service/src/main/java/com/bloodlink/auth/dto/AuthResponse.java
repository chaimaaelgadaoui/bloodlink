package com.bloodlink.auth.dto;

import com.bloodlink.auth.entity.Role;

public record AuthResponse(
        String token,
        String type,
        Long userId,
        String email,
        Role role,
        long expiresIn
) {
}