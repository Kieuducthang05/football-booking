package com.footballbooking.chat.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.chat.domain.ChatMessage;

import jakarta.persistence.LockModeType;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

	Optional<ChatMessage> findBySenderIdAndClientMessageId(
			Long senderId,
			UUID clientMessageId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select message from ChatMessage message where message.id = :messageId")
	Optional<ChatMessage> findByIdForUpdate(@Param("messageId") Long messageId);

	Optional<ChatMessage> findFirstByConversationIdOrderByCreatedAtDescIdDesc(
			Long conversationId);

	List<ChatMessage> findTop5ByConversationIdAndIdLessThanOrderByIdDesc(
			Long conversationId,
			Long messageId);

	List<ChatMessage> findTop5ByConversationIdAndIdGreaterThanOrderByIdAsc(
			Long conversationId,
			Long messageId);

	@Query("""
			select message
			from ChatMessage message
			where message.conversationId = :conversationId
			  and (
			    :hasCursor = false
			    or message.createdAt < :cursorCreatedAt
			    or (message.createdAt = :cursorCreatedAt and message.id < :cursorId)
			  )
			order by message.createdAt desc, message.id desc
			""")
	List<ChatMessage> findHistory(
			@Param("conversationId") Long conversationId,
			@Param("hasCursor") boolean hasCursor,
			@Param("cursorCreatedAt") Instant cursorCreatedAt,
			@Param("cursorId") Long cursorId,
			Pageable pageable);

	@Query("""
			select count(message)
			from ChatMessage message
			where message.conversationId = :conversationId
			  and message.senderId <> :userId
			  and message.id > :messageId
			""")
	int countUnreadAfter(
			@Param("conversationId") Long conversationId,
			@Param("userId") Long userId,
			@Param("messageId") Long messageId);

	@Query("""
			select message
			from ChatMessage message
			where message.conversationId = :conversationId
			  and message.id between :minimumId and :maximumId
			order by message.createdAt, message.id
			""")
	List<ChatMessage> findContext(
			@Param("conversationId") Long conversationId,
			@Param("minimumId") Long minimumId,
			@Param("maximumId") Long maximumId);
}
