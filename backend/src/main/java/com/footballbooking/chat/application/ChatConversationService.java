package com.footballbooking.chat.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.chat.api.ChatUnreadCountResponse;
import com.footballbooking.chat.api.ConversationResponse;
import com.footballbooking.chat.api.CreateDirectConversationRequest;
import com.footballbooking.chat.domain.ChatConversation;
import com.footballbooking.chat.domain.ChatConversationMember;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.common.api.CursorPageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class ChatConversationService {

	private final ChatConversationRepository conversationRepository;
	private final ChatConversationMemberRepository memberRepository;
	private final UserRepository userRepository;
	private final UserBlockService userBlockService;
	private final ChatAccessService accessService;
	private final ChatResponseAssembler responseAssembler;
	private final ChatCursorSupport cursorSupport;
	private final CurrentUserProvider currentUserProvider;
	private final ActivityRateLimitService rateLimitService;
	private final Clock clock;

	public ChatConversationService(
			ChatConversationRepository conversationRepository,
			ChatConversationMemberRepository memberRepository,
			UserRepository userRepository,
			UserBlockService userBlockService,
			ChatAccessService accessService,
			ChatResponseAssembler responseAssembler,
			ChatCursorSupport cursorSupport,
			CurrentUserProvider currentUserProvider,
			ActivityRateLimitService rateLimitService,
			Clock clock) {
		this.conversationRepository = conversationRepository;
		this.memberRepository = memberRepository;
		this.userRepository = userRepository;
		this.userBlockService = userBlockService;
		this.accessService = accessService;
		this.responseAssembler = responseAssembler;
		this.cursorSupport = cursorSupport;
		this.currentUserProvider = currentUserProvider;
		this.rateLimitService = rateLimitService;
		this.clock = clock;
	}

	@Transactional
	public ConversationResponse createDirect(CreateDirectConversationRequest request) {
		Long currentUserId = currentUserProvider.requireUserId();
		Long otherUserId = request.otherUserId();
		if (currentUserId.equals(otherUserId)) {
			throw new BusinessException(
					"SELF_CHAT_NOT_ALLOWED",
					"You cannot start a conversation with yourself",
					HttpStatus.BAD_REQUEST);
		}
		long firstId = Math.min(currentUserId, otherUserId);
		long secondId = Math.max(currentUserId, otherUserId);
		User first = lockActiveUser(firstId);
		User second = lockActiveUser(secondId);
		User current = first.getId().equals(currentUserId) ? first : second;
		User other = first.getId().equals(otherUserId) ? first : second;
		userBlockService.requireNotBlocked(current.getId(), other.getId());

		String directKey = firstId + ":" + secondId;
		ChatConversation existing = conversationRepository.findByDirectKey(directKey)
				.orElse(null);
		if (existing != null) {
			return responseAssembler.conversation(existing, currentUserId);
		}

		rateLimitService.check(
				ActivityRateLimitAction.CREATE_CONVERSATION,
				currentUserId);
		Instant now = clock.instant();
		ChatConversation conversation = conversationRepository.saveAndFlush(
				ChatConversation.direct(directKey, currentUserId, now));
		memberRepository.saveAllAndFlush(List.of(
				ChatConversationMember.join(conversation.getId(), firstId, now),
				ChatConversationMember.join(conversation.getId(), secondId, now)));
		return responseAssembler.conversation(conversation, currentUserId);
	}

	@Transactional(readOnly = true)
	public CursorPageResponse<ConversationResponse> list(String cursor, int size) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		int requestedSize = cursorSupport.validateSize(size);
		ChatCursorSupport.CursorPosition position = cursorSupport.decode(cursor);
		List<ChatConversation> conversations =
				conversationRepository.findOwnedConversations(
						userId,
						position.createdAt() != null,
						position.createdAt(),
						position.id(),
						PageRequest.of(0, requestedSize + 1));
		return cursorSupport.descendingPage(
				conversations,
				requestedSize,
				ChatConversation::sortTimestamp,
				ChatConversation::getId,
				selected -> responseAssembler.conversations(selected, userId));
	}

	@Transactional(readOnly = true)
	public ConversationResponse get(Long conversationId) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		return responseAssembler.conversation(
				accessService.requireOwnedConversation(conversationId, userId),
				userId);
	}

	@Transactional
	public ConversationResponse setMuted(Long conversationId, boolean enabled) {
		return updatePreference(conversationId, enabled, true);
	}

	@Transactional
	public ConversationResponse setArchived(Long conversationId, boolean enabled) {
		return updatePreference(conversationId, enabled, false);
	}

	@Transactional(readOnly = true)
	public ChatUnreadCountResponse unreadCount() {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		return new ChatUnreadCountResponse(memberRepository.sumUnreadByUserId(userId));
	}

	private ConversationResponse updatePreference(
			Long conversationId,
			boolean enabled,
			boolean muted) {
		Long userId = currentUserProvider.requireUserId();
		accessService.requireActiveUser(userId);
		ChatConversation conversation = conversationRepository.findOwnedByIdForUpdate(
				conversationId,
				userId)
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		ChatConversationMember member = memberRepository.findAllForUpdate(conversationId).stream()
				.filter(candidate -> candidate.getUserId().equals(userId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
		if (muted) {
			member.setMuted(enabled, clock.instant());
		}
		else {
			member.setArchived(enabled, clock.instant());
		}
		memberRepository.saveAndFlush(member);
		return responseAssembler.conversation(conversation, userId);
	}

	private User lockActiveUser(Long userId) {
		return userRepository.findByIdForUpdate(userId)
				.filter(User::isActive)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}
}
