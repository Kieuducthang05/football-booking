package com.footballbooking.community.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.community.domain.PostReaction;
import com.footballbooking.community.domain.PostReactionId;
import com.footballbooking.community.domain.PostReactionType;

public interface PostReactionRepository extends JpaRepository<PostReaction, PostReactionId> {

	@Modifying(flushAutomatically = true)
	@Query(value = """
			insert into community_post_reactions
			    (post_id, user_id, type, created_at, updated_at)
			values
			    (:postId, :userId, :reactionType, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
			on conflict (post_id, user_id) do nothing
			""", nativeQuery = true)
	int insertIfAbsent(
			@Param("postId") Long postId,
			@Param("userId") Long userId,
			@Param("reactionType") String reactionType);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
			update PostReaction reaction
			set reaction.type = :type,
			    reaction.updatedAt = CURRENT_TIMESTAMP
			where reaction.id.postId = :postId
			  and reaction.id.userId = :userId
			  and reaction.type <> :type
			""")
	int updateTypeIfDifferent(
			@Param("postId") Long postId,
			@Param("userId") Long userId,
			@Param("type") PostReactionType type);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
			delete from PostReaction reaction
			where reaction.id.postId = :postId
			  and reaction.id.userId = :userId
			""")
	int deleteOwned(
			@Param("postId") Long postId,
			@Param("userId") Long userId);

	@Query("""
			select reaction.type
			from PostReaction reaction
			where reaction.id.postId = :postId
			  and reaction.id.userId = :userId
			""")
	Optional<PostReactionType> findType(
			@Param("postId") Long postId,
			@Param("userId") Long userId);

	@Query("""
			select reaction.id.postId as postId,
			       reaction.type as type,
			       count(reaction) as count
			from PostReaction reaction
			where reaction.id.postId in :postIds
			group by reaction.id.postId, reaction.type
			""")
	List<ReactionCountView> summarize(@Param("postIds") Collection<Long> postIds);

	@Query("""
			select reaction.id.postId as postId,
			       reaction.type as type
			from PostReaction reaction
			where reaction.id.postId in :postIds
			  and reaction.id.userId = :userId
			""")
	List<MyReactionView> findMine(
			@Param("postIds") Collection<Long> postIds,
			@Param("userId") Long userId);

	interface ReactionCountView {
		Long getPostId();
		PostReactionType getType();
		long getCount();
	}

	interface MyReactionView {
		Long getPostId();
		PostReactionType getType();
	}
}
