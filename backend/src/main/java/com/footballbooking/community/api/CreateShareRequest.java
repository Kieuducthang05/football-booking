package com.footballbooking.community.api;

import jakarta.validation.constraints.Size;

public record CreateShareRequest(@Size(max = 5000) String body) {
}
