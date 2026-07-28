package com.footballbooking.chat.infrastructure;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.domain.ChatConversationMemberId;

import jakarta.persistence.LockModeType;

public interface ChatConversationMemberRepository
		extends JpaRepository<ChatConversationMember, ChatConversationMemberId> {

	List<ChatConversationMember> findAllByIdConversationIdOrderByIdUserId(
			Long conversationId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select member
			from ChatConversationMember member
			where member.id.conversationId = :conversationId
			order by member.id.userId
			""")
	List<ChatConversationMember> findAllForUpdate(
			@Param("conversationId") Long conversationId);

	boolean existsByIdConversationIdAndIdUserIdAndDeletedAtIsNull(
			Long conversationId,
			Long userId);

	@Query("""
			select coalesce(sum(member.unreadCount), 0)
			from ChatConversationMember member
			where member.id.userId = :userId
			  and member.deletedAt is null
			""")
	long sumUnreadByUserId(@Param("userId") Long userId);

	@Query("""
			select distinct other.id.userId
			from ChatConversationMember mine
			join ChatConversationMember other
			  on other.id.conversationId = mine.id.conversationId
			where mine.id.userId = :userId
			  and mine.deletedAt is null
			  and other.deletedAt is null
			  and other.id.userId <> :userId
			""")
	List<Long> findConversationPeerIds(@Param("userId") Long userId);
}
