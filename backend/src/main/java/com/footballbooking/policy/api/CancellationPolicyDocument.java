package com.footballbooking.policy.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record CancellationPolicyDocument(
        Long id, Long stadiumId, Long version, Instant createdAt, List<Tier> tiers) {

    public record Tier(@NotNull @Min(0) Long cutoffMinutes,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
            BigDecimal refundPercentage) { }

    public record Update(@NotEmpty @Size(max = 100) List<@NotNull @Valid Tier> tiers) { }
}
