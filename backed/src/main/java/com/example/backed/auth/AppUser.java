package com.example.backed.auth;

public record AppUser(
        Long id,
        String username,
        String displayName,
        UserRole role
) {}
