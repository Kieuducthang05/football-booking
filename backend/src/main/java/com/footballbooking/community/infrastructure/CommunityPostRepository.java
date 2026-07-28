package com.footballbooking.community.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;

import jakarta.persistence.LockModeType;

public interface CommunityPostRepository extends JpaRepository<CommunityPost, Long> {

	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			  and (
			    :hasCursor = false
			    or post.createdAt < :cursorCreatedAt
			    or (post.createdAt = :cursorCreatedAt and post.id < :cursorId)
			  )
			order by post.createdAt desc, post.id desc
			""")
	List<CommunityPost> findFeed(
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			  and post.author.id not in :blockedUserIds
			  and (
			    :hasCursor = false
			    or post.createdAt < :cursorCreatedAt
			    or (post.createdAt = :cursorCreatedAt and post.id < :cursorId)
			  )
			order by post.createdAt desc, post.id desc
			""")
	List<CommunityPost> findFeedExcludingAuthors(
			@Param("blockedUserIds") Collection<Long> blockedUserIds,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.author.id = :authorId
			  and post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			  and (
			    :hasCursor = false
			    or post.createdAt < :cursorCreatedAt
			    or (post.createdAt = :cursorCreatedAt and post.id < :cursorId)
			  )
			order by post.createdAt desc, post.id desc
			""")
	List<CommunityPost> findActiveByAuthor(
			@Param("authorId") Long authorId,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.id = :postId
			  and post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	Optional<CommunityPost> findActiveById(@Param("postId") Long postId);

	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.id = :postId
			  and post.author.id = :authorId
			  and post.status <> com.footballbooking.community.domain.CommunityContentStatus.DELETED
			""")
	Optional<CommunityPost> findOwnedById(
			@Param("postId") Long postId,
			@Param("authorId") Long authorId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = {"author", "sharedPost", "sharedPost.author"})
	@Query("""
			select post
			from CommunityPost post
			where post.id = :postId
			""")
	Optional<CommunityPost> findByIdForModeration(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.reactionCount = post.reactionCount + 1
			where post.id = :postId
			  and post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	int incrementReactionCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.reactionCount = case
			    when post.reactionCount > 0 then post.reactionCount - 1
			    else 0
			end
			where post.id = :postId
			""")
	int decrementReactionCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.commentCount = post.commentCount + 1
			where post.id = :postId
			  and post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	int incrementCommentCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.commentCount = case
			    when post.commentCount > 0 then post.commentCount - 1
			    else 0
			end
			where post.id = :postId
			""")
	int decrementCommentCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.shareCount = post.shareCount + 1
			where post.id = :postId
			  and post.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	int incrementShareCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityPost post
			set post.shareCount = case
			    when post.shareCount > 0 then post.shareCount - 1
			    else 0
			end
			where post.id = :postId
			""")
	int decrementShareCount(@Param("postId") Long postId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			update community_posts post
			set reaction_count = (
			        select count(*)
			        from community_post_reactions reaction
			        where reaction.post_id = post.id
			    ),
			    comment_count = (
			        select count(*)
			        from community_comments comment
			        where comment.post_id = post.id
			          and comment.status = 'ACTIVE'
			    ),
			    share_count = (
			        select count(*)
			        from community_posts shared
			        where shared.shared_post_id = post.id
			          and shared.status = 'ACTIVE'
			    ),
			    updated_at = CURRENT_TIMESTAMP,
			    version = version + 1
			""", nativeQuery = true)
	int rebuildAllCounters();

	long countByStatus(CommunityContentStatus status);
}
