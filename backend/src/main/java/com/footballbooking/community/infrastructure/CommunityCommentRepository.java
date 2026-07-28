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

import com.footballbooking.community.domain.CommunityComment;

import jakarta.persistence.LockModeType;

public interface CommunityCommentRepository extends JpaRepository<CommunityComment, Long> {

	@EntityGraph(attributePaths = {"author", "post", "post.author"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.post.id = :postId
			  and comment.parentComment is null
			  and (
			    comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			    or (
			      comment.status = com.footballbooking.community.domain.CommunityContentStatus.DELETED
			      and comment.replyCount > 0
			    )
			  )
			  and (
			    :hasCursor = false
			    or comment.createdAt > :cursorCreatedAt
			    or (comment.createdAt = :cursorCreatedAt and comment.id > :cursorId)
			  )
			order by comment.createdAt asc, comment.id asc
			""")
	List<CommunityComment> findRootComments(
			@Param("postId") Long postId,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "post", "post.author"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.post.id = :postId
			  and comment.parentComment is null
			  and comment.author.id not in :blockedUserIds
			  and (
			    comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			    or (
			      comment.status = com.footballbooking.community.domain.CommunityContentStatus.DELETED
			      and comment.replyCount > 0
			    )
			  )
			  and (
			    :hasCursor = false
			    or comment.createdAt > :cursorCreatedAt
			    or (comment.createdAt = :cursorCreatedAt and comment.id > :cursorId)
			  )
			order by comment.createdAt asc, comment.id asc
			""")
	List<CommunityComment> findRootCommentsExcludingAuthors(
			@Param("postId") Long postId,
			@Param("blockedUserIds") Collection<Long> blockedUserIds,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "post", "post.author", "parentComment"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.parentComment.id = :parentCommentId
			  and comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			  and (
			    :hasCursor = false
			    or comment.createdAt > :cursorCreatedAt
			    or (comment.createdAt = :cursorCreatedAt and comment.id > :cursorId)
			  )
			order by comment.createdAt asc, comment.id asc
			""")
	List<CommunityComment> findReplies(
			@Param("parentCommentId") Long parentCommentId,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "post", "post.author", "parentComment"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.parentComment.id = :parentCommentId
			  and comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			  and comment.author.id not in :blockedUserIds
			  and (
			    :hasCursor = false
			    or comment.createdAt > :cursorCreatedAt
			    or (comment.createdAt = :cursorCreatedAt and comment.id > :cursorId)
			  )
			order by comment.createdAt asc, comment.id asc
			""")
	List<CommunityComment> findRepliesExcludingAuthors(
			@Param("parentCommentId") Long parentCommentId,
			@Param("blockedUserIds") Collection<Long> blockedUserIds,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@EntityGraph(attributePaths = {"author", "post", "post.author", "parentComment", "parentComment.author"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.id = :commentId
			  and comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	Optional<CommunityComment> findActiveById(@Param("commentId") Long commentId);

	@EntityGraph(attributePaths = {"author", "post", "post.author", "parentComment", "parentComment.author"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.id = :commentId
			  and comment.author.id = :authorId
			  and comment.status <> com.footballbooking.community.domain.CommunityContentStatus.DELETED
			""")
	Optional<CommunityComment> findOwnedById(
			@Param("commentId") Long commentId,
			@Param("authorId") Long authorId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = {"author", "post", "post.author", "parentComment", "parentComment.author"})
	@Query("""
			select comment
			from CommunityComment comment
			where comment.id = :commentId
			""")
	Optional<CommunityComment> findByIdForModeration(@Param("commentId") Long commentId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityComment comment
			set comment.replyCount = comment.replyCount + 1
			where comment.id = :commentId
			  and comment.parentComment is null
			  and comment.status = com.footballbooking.community.domain.CommunityContentStatus.ACTIVE
			""")
	int incrementReplyCount(@Param("commentId") Long commentId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update CommunityComment comment
			set comment.replyCount = case
			    when comment.replyCount > 0 then comment.replyCount - 1
			    else 0
			end
			where comment.id = :commentId
			""")
	int decrementReplyCount(@Param("commentId") Long commentId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			update community_comments parent
			set reply_count = (
			        select count(*)
			        from community_comments reply
			        where reply.parent_comment_id = parent.id
			          and reply.status = 'ACTIVE'
			    ),
			    updated_at = CURRENT_TIMESTAMP,
			    version = version + 1
			where parent.parent_comment_id is null
			""", nativeQuery = true)
	int rebuildAllReplyCounters();
}
