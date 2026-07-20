package com.footballbooking.stadium.api;

import com.footballbooking.stadium.domain.StadiumStatus;

import jakarta.validation.constraints.NotNull;

public record ChangeStadiumStatusRequest(@NotNull StadiumStatus status) {
}
