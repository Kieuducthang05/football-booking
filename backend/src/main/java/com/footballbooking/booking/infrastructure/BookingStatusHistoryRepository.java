package com.footballbooking.booking.infrastructure;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.booking.domain.BookingStatusHistory;

public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, Long> {

	List<BookingStatusHistory> findAllByBookingIdOrderByCreatedAtAscIdAsc(Long bookingId);
}

