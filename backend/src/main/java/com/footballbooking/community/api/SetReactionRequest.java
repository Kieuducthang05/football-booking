package com.footballbooking.community.api;

import com.footballbooking.community.domain.PostReactionType;

import jakarta.validation.constraints.NotNull;

public record SetReactionRequest(@NotNull PostReactionType type) {
}
