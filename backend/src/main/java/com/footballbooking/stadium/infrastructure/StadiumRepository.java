package com.footballbooking.stadium.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;

public interface StadiumRepository extends JpaRepository<Stadium, Long> {

	List<Stadium> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);

	Optional<Stadium> findByIdAndOwnerId(Long id, Long ownerId);

	List<Stadium> findAllByStatusOrderByCreatedAtDesc(StadiumStatus status);

	Optional<Stadium> findByIdAndStatus(Long id, StadiumStatus status);
}
