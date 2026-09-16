package com.footballbooking.occupancy.infrastructure;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.occupancy.domain.LegacyOccupancyCase;

public interface LegacyOccupancyCaseRepository extends JpaRepository<LegacyOccupancyCase, UUID> {
}
