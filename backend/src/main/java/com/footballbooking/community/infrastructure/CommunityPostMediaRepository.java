package com.footballbooking.community.infrastructure;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.community.domain.CommunityPostMedia;
import com.footballbooking.community.domain.CommunityPostMediaId;

public interface CommunityPostMediaRepository
		extends JpaRepository<CommunityPostMedia, CommunityPostMediaId> {

	@Query("""
			select media
			from CommunityPostMedia media
			where media.id.postId in :postIds
			order by media.id.postId asc, media.position asc
			""")
	List<CommunityPostMedia> findAllByPostIds(@Param("postIds") Collection<Long> postIds);

	long countByIdPostId(Long postId);

	@Query(value = """
			select exists (
			    select 1
			    from community_post_media media
			    join community_posts post on post.id = media.post_id
			    where media.file_id = :fileId
			      and post.status = 'ACTIVE'
			      and not exists (
			          select 1
			          from user_blocks block
			          where (block.blocker_id = :userId and block.blocked_id = post.author_id)
			             or (block.blocker_id = post.author_id and block.blocked_id = :userId)
			      )
			)
			""", nativeQuery = true)
	boolean existsAccessibleMedia(
			@Param("fileId") Long fileId,
			@Param("userId") Long userId);
}
