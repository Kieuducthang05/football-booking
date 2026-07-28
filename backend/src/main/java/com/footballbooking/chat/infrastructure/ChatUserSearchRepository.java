package com.footballbooking.chat.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.footballbooking.user.domain.User;

public interface ChatUserSearchRepository extends Repository<User, Long> {

	@Query("""
			select user
			from User user
			where user.status = com.footballbooking.user.domain.UserStatus.ACTIVE
			  and user.id <> :currentUserId
			  and locate(lower(:query), lower(user.fullName)) > 0
			  and not exists (
			    select block
			    from UserBlock block
			    where (
			      block.id.blockerId = :currentUserId
			      and block.id.blockedId = user.id
			    ) or (
			      block.id.blockerId = user.id
			      and block.id.blockedId = :currentUserId
			    )
			  )
			order by user.fullName, user.id
			""")
	Page<User> searchAvailableUsers(
			@Param("currentUserId") Long currentUserId,
			@Param("query") String query,
			Pageable pageable);
}
