package com.footballbooking.review.infrastructure;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.review.domain.Review;
import com.footballbooking.review.domain.ReviewStatus;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	boolean existsByBookingId(Long bookingId);

	@Query("""
			select review
			from Review review
			join fetch review.customer
			where review.id = :id
			  and review.customer.id = :customerId
			  and review.status <> com.footballbooking.review.domain.ReviewStatus.DELETED
			""")
	Optional<Review> findOwnedById(
			@Param("id") Long id,
			@Param("customerId") Long customerId);

	@Query(
			value = """
					select review
					from Review review
					join fetch review.customer
					where review.stadium.id = :stadiumId and review.status = :status
					""",
			countQuery = """
					select count(review)
					from Review review
					where review.stadium.id = :stadiumId and review.status = :status
					""")
	Page<Review> findPublicByStadiumId(
			@Param("stadiumId") Long stadiumId,
			@Param("status") ReviewStatus status,
			Pageable pageable);

	@Query("""
			select avg(review.rating)
			from Review review
			where review.stadium.id = :stadiumId and review.status = :status
			""")
	Double findAverageRating(
			@Param("stadiumId") Long stadiumId,
			@Param("status") ReviewStatus status);

	long countByStadiumIdAndStatus(Long stadiumId, ReviewStatus status);
}
