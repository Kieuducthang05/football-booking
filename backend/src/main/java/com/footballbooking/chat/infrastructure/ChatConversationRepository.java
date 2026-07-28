package com.footballbooking.chat.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.chat.domain.ChatConversation;

import jakarta.persistence.LockModeType;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {

	Optional<ChatConversation> findByDirectKey(String directKey);

	@Query("""
			select conversation
			from ChatConversation conversation
			join ChatConversationMember member
			  on member.id.conversationId = conversation.id
			where member.id.userId = :userId
			  and member.deletedAt is null
			  and (
			    :hasCursor = false
			    or coalesce(conversation.lastMessageAt, conversation.createdAt) < :cursorCreatedAt
			    or (
			      coalesce(conversation.lastMessageAt, conversation.createdAt) = :cursorCreatedAt
			      and conversation.id < :cursorId
			    )
			  )
			order by coalesce(conversation.lastMessageAt, conversation.createdAt) desc,
			         conversation.id desc
			""")
	List<ChatConversation> findOwnedConversations(
			@Param("userId") Long userId,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@Query("""
			select conversation
			from ChatConversation conversation
			join ChatConversationMember member
			  on member.id.conversationId = conversation.id
			where conversation.id = :conversationId
			  and member.id.userId = :userId
			  and member.deletedAt is null
			""")
	Optional<ChatConversation> findOwnedById(
			@Param("conversationId") Long conversationId,
			@Param("userId") Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select conversation
			from ChatConversation conversation
			join ChatConversationMember member
			  on member.id.conversationId = conversation.id
			where conversation.id = :conversationId
			  and member.id.userId = :userId
			  and member.deletedAt is null
			""")
	Optional<ChatConversation> findOwnedByIdForUpdate(
			@Param("conversationId") Long conversationId,
			@Param("userId") Long userId);
}
