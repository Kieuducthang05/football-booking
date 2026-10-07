package com.footballbooking.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.footballbooking.community.api.SharedPostResponse;
import com.footballbooking.community.application.CommunityResponseAssembler;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.CommunityPost;
import com.footballbooking.community.domain.CommunityPostMedia;
import com.footballbooking.community.infrastructure.CommunityPostMediaRepository;
import com.footballbooking.community.infrastructure.PostReactionRepository;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.user.domain.User;

class CommunitySharedPostPrivacyTests {

	private final CommunityPostMediaRepository media = mock(CommunityPostMediaRepository.class);
	private final PostReactionRepository reactions = mock(PostReactionRepository.class);
	private final StoredFileService files = mock(StoredFileService.class);
	private final UserBlockService blocks = mock(UserBlockService.class);
	private final CommunityResponseAssembler assembler = new CommunityResponseAssembler(media, reactions, files, blocks);
	private final CommunityPost original = identified(CommunityPost.create(user(1L), "Private original"), 10L);
	private final CommunityPost share = identified(CommunityPost.share(user(2L), "Sharer's own words", original), 20L);
	private final Long viewer = 3L;

	@Test
	void blockedOriginalIsRedactedAndItsMediaIsNotLoaded() {
		when(blocks.findBlockedUserIdsInEitherDirection(viewer)).thenReturn(Set.of(1L));
		var response = assembler.post(share, viewer);
		assertRedacted(response.sharedPost());
		assertThat(response.body()).isEqualTo("Sharer's own words");
		assertThat(response.author().id()).isEqualTo(2L);
		verify(media).findAllByPostIds(Set.of(20L));
		verifyNoInteractions(files);
	}

	@Test
	void rechecksBlocksAfterSharingAndRestoresVisibilityAfterUnblock() {
		when(blocks.findBlockedUserIdsInEitherDirection(viewer))
				.thenReturn(Set.of(), Set.of(1L), Set.of());
		assertThat(assembler.post(share, viewer).sharedPost().available()).isTrue();
		assertRedacted(assembler.post(share, viewer).sharedPost());
		assertThat(assembler.post(share, viewer).sharedPost().body()).isEqualTo("Private original");
		verify(blocks, times(3)).findBlockedUserIdsInEitherDirection(viewer);
	}

	@ParameterizedTest
	@EnumSource(value = CommunityContentStatus.class, names = {"HIDDEN", "DELETED"})
	void unavailableOriginalDoesNotLeakAuthorOrModerationMetadata(CommunityContentStatus status) {
		ReflectionTestUtils.setField(original, "status", status);
		assertRedacted(assembler.post(share, viewer).sharedPost());
		verify(media).findAllByPostIds(Set.of(20L));
		verifyNoInteractions(files);
	}

	@Test
	void availableOriginalKeepsAuthorBodyAndMedia() {
		when(media.findAllByPostIds(anyCollection())).thenReturn(List.of(CommunityPostMedia.attach(original, 50L, 0)));
		when(files.findDescriptors(List.of(50L))).thenReturn(List.of(new StoredFileDescriptor(
				50L, 1L, StoredFilePurpose.POST_MEDIA, StoredFileStatus.ATTACHED,
				"photo.png", "image/png", 100L, null, null, null, Instant.EPOCH)));
		var response = assembler.post(share, viewer).sharedPost();
		assertThat(response.available()).isTrue();
		assertThat(response.author().id()).isEqualTo(1L);
		assertThat(response.body()).isEqualTo("Private original");
		assertThat(response.media()).singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(50L));
		verify(media).findAllByPostIds(Set.of(10L, 20L));
	}

	@Test
	void oneBlockLookupPerPageAndOrdinaryPostsAreUnchanged() {
		var ordinary = identified(CommunityPost.create(user(4L), "Ordinary"), 30L);
		when(blocks.findBlockedUserIdsInEitherDirection(viewer)).thenReturn(Set.of(1L));
		var page = assembler.posts(List.of(share, ordinary), viewer);
		assertRedacted(page.getFirst().sharedPost());
		assertThat(page.get(1).sharedPost()).isNull();
		assertThat(page.get(1).body()).isEqualTo("Ordinary");
		verify(blocks).findBlockedUserIdsInEitherDirection(viewer);
	}

	@Test
	void emptyPageDoesNotQueryRepositories() {
		assertThat(assembler.posts(List.of(), viewer)).isEmpty();
		verifyNoInteractions(blocks, media, reactions, files);
	}

	private void assertRedacted(SharedPostResponse response) {
		assertThat(response.id()).isEqualTo(10L);
		assertThat(response.available()).isFalse();
		assertThat(response.author()).isNull();
		assertThat(response.body()).isNull();
		assertThat(response.media()).isEmpty();
		assertThat(response.status()).isNull();
		assertThat(response.createdAt()).isNull();
	}

	private static User user(Long id) {
		User user = User.createCustomer("user" + id + "@example.test", null, "unused", "User " + id);
		ReflectionTestUtils.setField(user, "id", id);
		return user;
	}

	private static CommunityPost identified(CommunityPost post, Long id) {
		ReflectionTestUtils.setField(post, "id", id);
		ReflectionTestUtils.setField(post, "createdAt", Instant.EPOCH);
		return post;
	}
}
