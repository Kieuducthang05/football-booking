package com.footballbooking.community.api;

import jakarta.validation.constraints.Size;

public record UpdatePostRequest(@Size(max = 5000) String body) {
}
