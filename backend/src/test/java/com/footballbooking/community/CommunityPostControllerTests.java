package com.footballbooking.community;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;
import com.footballbooking.community.api.CommunityPostController;
import com.footballbooking.community.api.CreateShareRequest;
import com.footballbooking.community.application.CommunityFeedService;
import com.footballbooking.community.application.CommunityPostService;
import com.footballbooking.community.application.CommunityShareService;

class CommunityPostControllerTests {

	@Test
	void checksShareRateLimitBeforeCreatingShare() {
		CommunityFeedService feedService = mock(CommunityFeedService.class);
		CommunityPostService postService = mock(CommunityPostService.class);
		CommunityShareService shareService = mock(CommunityShareService.class);
		ActivityRateLimitService rateLimitService = mock(ActivityRateLimitService.class);
		CommunityPostController controller = new CommunityPostController(
				feedService,
				postService,
				shareService,
				rateLimitService);
		CreateShareRequest request = mock(CreateShareRequest.class);

		controller.share(42L, request);

		InOrder order = inOrder(rateLimitService, shareService);
		order.verify(rateLimitService).check(ActivityRateLimitAction.SHARE_POST);
		order.verify(shareService).share(42L, request);
	}
}
