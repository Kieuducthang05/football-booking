package com.footballbooking.notification.infrastructure;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.notification.domain.Notification;

import jakarta.persistence.LockModeType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	Page<Notification> findAllByUserId(Long userId, Pageable pageable);

	Page<Notification> findAllByUserIdAndReadAtIsNull(Long userId, Pageable pageable);

	long countByUserIdAndReadAtIsNull(Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select notification from Notification notification where notification.id = :id and notification.user.id = :userId")
	Optional<Notification> findOwnedByIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Notification notification set notification.readAt = :readAt where notification.user.id = :userId and notification.readAt is null")
	int markAllRead(@Param("userId") Long userId, @Param("readAt") Instant readAt);
}
