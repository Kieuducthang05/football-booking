package com.footballbooking.payment.api;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MarkCashPaidRequest(
        @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String commandKey,
        @NotBlank @Size(max=500) String reason,
        @NotBlank @Size(max=100) String reference) {
    @JsonAnySetter public void reject(String name, Object value) {
        throw new IllegalArgumentException("Unknown cash collection field");
    }
}
