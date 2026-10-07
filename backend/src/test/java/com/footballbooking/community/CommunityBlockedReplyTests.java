package com.footballbooking.community;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.community.api.CreateCommentRequest;
import com.footballbooking.community.application.CommunityAccessService;
import com.footballbooking.community.application.CommunityCommentService;
import com.footballbooking.community.application.CommunityCursorSupport;
import com.footballbooking.community.domain.CommunityComment;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

class CommunityBlockedReplyTests {
	private final CommunityCommentRepository comments = mock(CommunityCommentRepository.class);
	private final CommunityPostRepository posts = mock(CommunityPostRepository.class);
	private final CommunityAccessService access = mock(CommunityAccessService.class);
	private final CurrentUserProvider current = mock(CurrentUserProvider.class);
	private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
	private final CommunityCommentService service = new CommunityCommentService(
			comments, posts, access, mock(CommunityCursorSupport.class), current, events, Clock.systemUTC());
	private final User viewer = user(3L);
	private final CommunityPost post = identified(CommunityPost.create(user(1L), "Discussion"), 10L);
	private final CommunityComment parent = CommunityComment.create(post, user(2L), "Parent");

	@BeforeEach
	void setup() {
		ReflectionTestUtils.setField(parent, "id", 20L);
		when(current.requireUserId()).thenReturn(viewer.getId());
		when(comments.findActiveById(20L)).thenReturn(java.util.Optional.of(parent));
		when(access.requireActiveUser(viewer.getId())).thenReturn(viewer);
		when(access.requireVisiblePost(10L, viewer.getId())).thenReturn(post);
	}

	@Test
	void replyChecksTheParentAuthorBeforePersistingOrNotifying() {
		doThrow(new BusinessException("USER_INTERACTION_BLOCKED", "Blocked", HttpStatus.FORBIDDEN))
				.when(access).requireUsersCanInteract(3L, 2L);
		assertThatThrownBy(() -> service.reply(20L, new CreateCommentRequest("Blocked reply")))
				.isInstanceOf(BusinessException.class);
		verify(access).requireUsersCanInteract(3L, 2L);
		verify(comments, never()).saveAndFlush(any());
		verifyNoInteractions(posts, events);
	}

	@Test
	void repliesToBlockedParentReturnNotFoundBeforeQueryingChildren() {
		when(access.blockedUserIds(3L)).thenReturn(Set.of(2L));
		assertThatThrownBy(() -> service.replies(20L, null, 20))
				.isInstanceOf(ResourceNotFoundException.class);
		verify(comments, never()).findReplies(anyLong(), anyBoolean(), any(), any(), any());
		verify(comments, never()).findRepliesExcludingAuthors(anyLong(), any(), anyBoolean(), any(), any(), any());
	}

	private static User user(Long id) {
		User user = User.createCustomer("user" + id + "@example.test", null, "unused", "User " + id);
		ReflectionTestUtils.setField(user, "id", id);
		return user;
	}

	private static CommunityPost identified(CommunityPost post, Long id) {
		ReflectionTestUtils.setField(post, "id", id);
		return post;
	}
}
