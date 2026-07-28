package com.footballbooking.chat.infrastructure;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.chat.domain.ChatMessageAttachment;
import com.footballbooking.chat.domain.ChatMessageAttachmentId;

public interface ChatMessageAttachmentRepository
		extends JpaRepository<ChatMessageAttachment, ChatMessageAttachmentId> {

	List<ChatMessageAttachment> findAllByIdMessageIdInOrderByIdMessageIdAscPositionAsc(
			Collection<Long> messageIds);

	long countByIdMessageId(Long messageId);

	@Query("""
			select case when count(attachment) > 0 then true else false end
			from ChatMessageAttachment attachment
			join ChatMessage message on message.id = attachment.id.messageId
			join ChatConversationMember member
			  on member.id.conversationId = message.conversationId
			where attachment.id.fileId = :fileId
			  and member.id.userId = :userId
			  and member.deletedAt is null
			  and message.status = com.footballbooking.chat.domain.MessageStatus.ACTIVE
			""")
	boolean existsAccessibleAttachment(
			@Param("fileId") Long fileId,
			@Param("userId") Long userId);
}
