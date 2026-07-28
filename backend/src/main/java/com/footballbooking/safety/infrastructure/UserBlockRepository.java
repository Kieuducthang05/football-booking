package com.footballbooking.safety.infrastructure;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.safety.domain.UserBlock;
import com.footballbooking.safety.domain.UserBlockId;

public interface UserBlockRepository extends JpaRepository<UserBlock, UserBlockId> {

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			value = """
					INSERT INTO user_blocks (blocker_id, blocked_id, created_at)
					VALUES (:blockerId, :blockedId, CURRENT_TIMESTAMP)
					ON CONFLICT (blocker_id, blocked_id) DO NOTHING
					""",
			nativeQuery = true)
	int insertIfAbsent(
			@Param("blockerId") Long blockerId,
			@Param("blockedId") Long blockedId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			delete from UserBlock block
			where block.id.blockerId = :blockerId
			  and block.id.blockedId = :blockedId
			""")
	int deleteByUsers(
			@Param("blockerId") Long blockerId,
			@Param("blockedId") Long blockedId);

	@Query("""
			select block
			from UserBlock block
			where block.id.blockerId = :blockerId
			""")
	Page<UserBlock> findAllBlockedBy(
			@Param("blockerId") Long blockerId,
			Pageable pageable);

	@Query("""
			select (count(block) > 0)
			from UserBlock block
			where (block.id.blockerId = :firstUserId and block.id.blockedId = :secondUserId)
			   or (block.id.blockerId = :secondUserId and block.id.blockedId = :firstUserId)
			""")
	boolean existsInEitherDirection(
			@Param("firstUserId") Long firstUserId,
			@Param("secondUserId") Long secondUserId);

	@Query("""
			select case
				when block.id.blockerId = :userId then block.id.blockedId
				else block.id.blockerId
			end
			from UserBlock block
			where block.id.blockerId = :userId or block.id.blockedId = :userId
			""")
	List<Long> findBlockedUserIdsInEitherDirection(@Param("userId") Long userId);
}
