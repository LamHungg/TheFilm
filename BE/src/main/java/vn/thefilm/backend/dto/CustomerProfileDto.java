package vn.thefilm.backend.dto;

import java.time.LocalDate;

public record CustomerProfileDto(
        Long appUserId,
        String email,
        String displayName,
        String phone,
        Long preferredCinemaId,
        String preferredLocale,
        LocalDate dateOfBirth,
        Long loyaltyPoints,
        String memberTier,
        boolean emailVerified) {
}
