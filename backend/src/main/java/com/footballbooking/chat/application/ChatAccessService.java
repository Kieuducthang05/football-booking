package com.footballbooking.chat.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
public class ChatAccessService {

	private final ChatConversationRepository conversationRepository;
	private final ChatConversationMemberRepository memberRepository;
	private final UserRepository userRepository;
	private final UserBlockService userBlockService;

	public ChatAccessService(
			ChatConversationRepository conversationRepository,
			ChatConversationMemberRepository memberRepository,
			UserRepository userRepository,
			UserBlockService userBlockService) {
		this.conversationRepository = conversationRepository;
		this.memberRepository = memberRepository;
		this.userRepository = userRepository;
		this.userBlockService = userBlockService;
	}

	@Transactional(readOnly = true)
	public User requireActiveUser(Long userId) {
		return userRepository.findById(userId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}

	@Transactional(readOnly = true)
	public ChatConversation requireOwnedConversation(
			Long conversationId,
			Long userId) {
		return conversationRepository.findOwnedById(conversationId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
	}

	@Transactional(readOnly = true)
	public List<ChatConversationMember> requireDirectMembers(Long conversationId) {
		List<ChatConversationMember> members =
				memberRepository.findAllByIdConversationIdOrderByIdUserId(conversationId);
		if (members.size() != 2) {
			throw new IllegalStateException(
					"Direct conversation must contain exactly two members");
		}
		return members;
	}

	public Long otherUserId(
			List<ChatConversationMember> members,
			Long currentUserId) {
		return members.stream()
				.map(ChatConversationMember::getUserId)
				.filter(userId -> !userId.equals(currentUserId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
	}

	public void requireCanMessage(Long firstUserId, Long secondUserId) {
		userBlockService.requireNotBlocked(firstUserId, secondUserId);
	}

	public boolean isBlocked(Long firstUserId, Long secondUserId) {
		return userBlockService.isBlockedEitherDirection(firstUserId, secondUserId);
	}

	public boolean hasBlocked(Long blockerId, Long blockedId) {
		return userBlockService.hasBlocked(blockerId, blockedId);
	}
}
