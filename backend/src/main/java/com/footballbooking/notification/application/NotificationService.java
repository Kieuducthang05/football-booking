package com.footballbooking.notification.application;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.admin.application.StadiumModeratedEvent;
import com.footballbooking.booking.application.BookingCreatedEvent;
import com.footballbooking.booking.application.BookingStatusChangedEvent;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.chat.application.event.ChatNotificationRequestedEvent;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.community.application.event.CommentRepliedEvent;
import com.footballbooking.community.application.event.CommunityContentModeratedEvent;
import com.footballbooking.community.application.event.PostCommentedEvent;
import com.footballbooking.community.application.event.PostSharedEvent;
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.notification.api.MarkAllReadResponse;
import com.footballbooking.notification.api.NotificationResponse;
import com.footballbooking.notification.api.UnreadCountResponse;
import com.footballbooking.notification.domain.Notification;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.owner.application.OwnerRequestDecisionEvent;
import com.footballbooking.owner.application.OwnerRequestSubmittedEvent;
import com.footballbooking.owner.domain.OwnerRequestStatus;
import com.footballbooking.payment.application.PaymentStatusChangedEvent;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class NotificationService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final NotificationRepository notificationRepository;
	private final UserRepository userRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public NotificationService(
			NotificationRepository notificationRepository,
			UserRepository userRepository,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			Clock clock) {
		this.notificationRepository = notificationRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<NotificationResponse> list(Boolean unread, int page, int size) {
		validatePage(page, size);
		Long userId = currentUserProvider.requireUserId();
		PageRequest pageRequest = PageRequest.of(
				page,
				size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
		Page<Notification> result = Boolean.TRUE.equals(unread)
				? notificationRepository.findAllByUserIdAndReadAtIsNull(userId, pageRequest)
				: notificationRepository.findAllByUserId(userId, pageRequest);
		return PageResponse.of(
				result.getContent().stream().map(NotificationResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	@Transactional(readOnly = true)
	public UnreadCountResponse unreadCount() {
		return new UnreadCountResponse(notificationRepository.countByUserIdAndReadAtIsNull(
				currentUserProvider.requireUserId()));
	}

	@Transactional
	public NotificationResponse markRead(Long notificationId) {
		Notification notification = notificationRepository.findOwnedByIdForUpdate(
				notificationId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
		if (notification.markRead(clock.instant())) {
			notificationRepository.saveAndFlush(notification);
		}
		return NotificationResponse.from(notification);
	}

	@Transactional
	public MarkAllReadResponse markAllRead() {
		return new MarkAllReadResponse(notificationRepository.markAllRead(
				currentUserProvider.requireUserId(),
				clock.instant()));
	}

	@EventListener
	@Transactional
	public void onOwnerRequestSubmitted(OwnerRequestSubmittedEvent event) {
		for (User admin : userRepository.findAllByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)) {
			create(
					admin,
					NotificationType.OWNER_REQUEST_SUBMITTED,
					"New owner request",
					"A new owner request requires review: " + event.businessName(),
					"OWNER_REQUEST",
					event.requestId());
		}
	}

	@EventListener
	@Transactional
	public void onOwnerRequestDecision(OwnerRequestDecisionEvent event) {
		boolean approved = event.status() == OwnerRequestStatus.APPROVED;
		create(
				requireUser(event.userId()),
				approved ? NotificationType.OWNER_REQUEST_APPROVED : NotificationType.OWNER_REQUEST_REJECTED,
				approved ? "Owner request approved" : "Owner request rejected",
				approved
						? "Your owner request has been approved."
						: "Your owner request was rejected: " + event.rejectionReason(),
				"OWNER_REQUEST",
				event.requestId());
	}

	@EventListener
	@Transactional
	public void onStadiumModerated(StadiumModeratedEvent event) {
		boolean approved = event.status() == StadiumStatus.ACTIVE;
		create(
				requireUser(event.ownerId()),
				approved ? NotificationType.STADIUM_APPROVED : NotificationType.STADIUM_REJECTED,
				approved ? "Stadium approved" : "Stadium rejected",
				approved
						? "Your stadium '" + event.stadiumName() + "' has been approved."
						: "Your stadium '" + event.stadiumName() + "' was rejected: " + event.reason(),
				"STADIUM",
				event.stadiumId());
	}

	@EventListener
	@Transactional
	public void onBookingCreated(BookingCreatedEvent event) {
		create(
				requireUser(event.ownerId()),
				NotificationType.BOOKING_CREATED,
				"New booking",
				"A new booking is awaiting confirmation: " + event.bookingCode(),
				"BOOKING",
				event.bookingId());
	}

	@EventListener
	@Transactional
	public void onBookingStatusChanged(BookingStatusChangedEvent event) {
		NotificationTemplate template = bookingTemplate(event.newStatus(), event.reason());
		Long recipientId = event.changedByUserId().equals(event.customerId())
				? event.ownerId()
				: event.customerId();
		create(
				requireUser(recipientId),
				template.type(),
				template.title(),
				template.message(),
				"BOOKING",
				event.bookingId());
	}

	@EventListener
	@Transactional
	public void onPaymentStatusChanged(PaymentStatusChangedEvent event) {
		NotificationTemplate template = paymentTemplate(event.newStatus());
		Set<Long> recipientIds = new LinkedHashSet<>();
		recipientIds.add(event.customerId());
		recipientIds.add(event.ownerId());
		for (Long recipientId : recipientIds) {
			create(
					requireUser(recipientId),
					template.type(),
					template.title(),
					template.message(),
					"PAYMENT",
					event.paymentId());
		}
	}

	@EventListener
	@Transactional
	public void onPostCommented(PostCommentedEvent event) {
		if (event.actorId().equals(event.recipientId())) {
			return;
		}
		createInApp(
				requireUser(event.recipientId()),
				NotificationType.POST_COMMENTED,
				"New comment",
				event.actorName() + " commented on your community post.",
				"COMMUNITY_POST",
				event.postId());
	}

	@EventListener
	@Transactional
	public void onCommentReplied(CommentRepliedEvent event) {
		if (event.actorId().equals(event.recipientId())) {
			return;
		}
		createInApp(
				requireUser(event.recipientId()),
				NotificationType.COMMENT_REPLIED,
				"New reply",
				event.actorName() + " replied to your community comment.",
				"COMMUNITY_POST",
				event.postId());
	}

	@EventListener
	@Transactional
	public void onPostShared(PostSharedEvent event) {
		if (event.actorId().equals(event.recipientId())) {
			return;
		}
		createInApp(
				requireUser(event.recipientId()),
				NotificationType.POST_SHARED,
				"Post shared",
				event.actorName() + " shared your community post.",
				"COMMUNITY_POST",
				event.postId());
	}

	@EventListener
	@Transactional
	public void onCommunityContentModerated(CommunityContentModeratedEvent event) {
		if (event.status() != CommunityContentStatus.HIDDEN) {
			return;
		}
		createInApp(
				requireUser(event.recipientId()),
				NotificationType.COMMUNITY_CONTENT_MODERATED,
				"Community content hidden",
				"Your community " + event.targetType().toLowerCase()
						+ " was hidden by a moderator.",
				"COMMUNITY_POST",
				event.postId());
	}

	@EventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void onChatMessageReceived(ChatNotificationRequestedEvent event) {
		createInApp(
				requireUser(event.recipientId()),
				NotificationType.CHAT_MESSAGE_RECEIVED,
				"Tin nhắn mới",
				event.senderName() + ": " + event.preview(),
				"CHAT_CONVERSATION",
				event.conversationId());
	}

	private void create(
			User user,
			NotificationType type,
			String title,
			String message,
			String referenceType,
			Long referenceId) {
		create(user, type, title, message, referenceType, referenceId, true);
	}

	private void createInApp(
			User user,
			NotificationType type,
			String title,
			String message,
			String referenceType,
			Long referenceId) {
		create(user, type, title, message, referenceType, referenceId, false);
	}

	private void create(
			User user,
			NotificationType type,
			String title,
			String message,
			String referenceType,
			Long referenceId,
			boolean deliverEmail) {
		Notification saved = notificationRepository.saveAndFlush(Notification.create(
				user,
				type,
				title,
				message,
				referenceType,
				referenceId));
		if (deliverEmail) {
			eventPublisher.publishEvent(new NotificationCreatedEvent(
					saved.getId(),
					user.getEmail(),
					title,
					message));
		}
	}

	private User requireUser(Long userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("Notification recipient not found"));
	}

	private NotificationTemplate bookingTemplate(BookingStatus status, String reason) {
		return switch (status) {
			case CONFIRMED -> new NotificationTemplate(
					NotificationType.BOOKING_CONFIRMED,
					"Booking confirmed",
					"Your booking has been confirmed.");
			case REJECTED -> new NotificationTemplate(
					NotificationType.BOOKING_REJECTED,
					"Booking rejected",
					"Your booking was rejected: " + reason);
			case COMPLETED -> new NotificationTemplate(
					NotificationType.BOOKING_COMPLETED,
					"Booking completed",
					"Your booking has been completed.");
			case CANCELLED -> new NotificationTemplate(
					NotificationType.BOOKING_CANCELLED,
					"Booking cancelled",
					"A booking has been cancelled.");
			default -> new NotificationTemplate(
					NotificationType.BOOKING_STATUS_CHANGED,
					"Booking status changed",
					"Booking status changed to " + status + ".");
		};
	}

	private NotificationTemplate paymentTemplate(PaymentStatus status) {
		return switch (status) {
			case PAID -> new NotificationTemplate(
					NotificationType.PAYMENT_PAID,
					"Payment completed",
					"A booking payment has been completed.");
			case REFUNDED -> new NotificationTemplate(
					NotificationType.PAYMENT_REFUNDED,
					"Payment refunded",
					"A booking payment has been refunded.");
			case FAILED -> new NotificationTemplate(
					NotificationType.PAYMENT_FAILED,
					"Payment failed",
					"A booking payment has failed.");
			case CANCELLED -> new NotificationTemplate(
					NotificationType.PAYMENT_CANCELLED,
					"Payment cancelled",
					"A booking payment has been cancelled.");
			case PENDING -> throw new IllegalArgumentException("Pending payments are not notified");
		};
	}

	private void validatePage(int page, int size) {
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
		}
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private record NotificationTemplate(NotificationType type, String title, String message) {
	}
}
