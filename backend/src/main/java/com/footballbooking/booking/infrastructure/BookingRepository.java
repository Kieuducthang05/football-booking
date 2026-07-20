package com.footballbooking.booking.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.booking.domain.Booking;

public interface BookingRepository extends JpaRepository<Booking, Long> {
}
