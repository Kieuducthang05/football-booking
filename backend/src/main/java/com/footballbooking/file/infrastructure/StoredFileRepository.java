package com.footballbooking.file.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.file.domain.StoredFile;

import jakarta.persistence.LockModeType;

public interface StoredFileRepository extends JpaRepository<StoredFile, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select file from StoredFile file
			where file.status = com.footballbooking.file.domain.StoredFileStatus.DELETED
			  and file.physicalDeletedAt is null
			order by file.updatedAt, file.id
			""")
	List<StoredFile> findPendingPhysicalDeletionForUpdate(Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select file from StoredFile file where file.id = :id")
	Optional<StoredFile> findByIdForUpdate(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select file
			from StoredFile file
			where file.id in :ids
			order by file.id
			""")
	List<StoredFile> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select file
			from StoredFile file
			where file.status = com.footballbooking.file.domain.StoredFileStatus.TEMPORARY
			  and file.expiresAt <= :now
			order by file.expiresAt, file.id
			""")
	List<StoredFile> findExpiredTemporaryFilesForUpdate(
			@Param("now") Instant now,
			Pageable pageable);
}
