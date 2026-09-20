package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.Refund;
import com.footballbooking.payment.domain.RefundStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

import jakarta.persistence.EntityManagerFactory;

@SpringBootTest
class PaymentRefundPersistenceIntegrationTests extends PostgresIntegrationTest {

	private static final BigDecimal AMOUNT = new BigDecimal("500000.00");

	@Autowired
	private PaymentRepository paymentRepository;

	@Autowired
	private RefundRepository refundRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@BeforeEach
	void setUp() {
		cleanDatabase();
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void databaseAcceptsOnlyCanonicalPaymentAndRefundStatuses() {
		Payment payment = pendingPayment(PaymentMethod.VNPAY);
		Long paymentId = payment.getId();

		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE payments SET status = 'REFUNDED' WHERE id = ?", paymentId))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE payments SET status = 'PAID_OFFLINE' WHERE id = ?", paymentId))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE payments SET status = 'UNEXPECTED' WHERE id = ?", paymentId))
				.isInstanceOf(DataIntegrityViolationException.class);

		payment.markPaid("VNPAY-S201-PAID", Instant.parse("2026-09-19T08:00:00Z"));
		payment = paymentRepository.saveAndFlush(payment);
		assertThat(refundRepository.findAllByPaymentIdOrderByCreatedAtDescIdDesc(paymentId))
				.isEmpty();
		Refund refund = refundRepository.saveAndFlush(Refund.createPending(
				payment,
				new BigDecimal("100000.00"),
				"RF-S201-STATUS",
				"Partial refund persistence test",
				Instant.parse("2026-09-19T09:00:00Z")));

		assertThat(refund.getStatus()).isEqualTo(RefundStatus.REFUND_PENDING);
		assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET status = 'NONE' WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET status = 'FAILED' WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET status = 'UNEXPECTED' WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void refundedRequiresAcknowledgementAndEvidenceWhileValidEvidencePersists() {
		Payment payment = paidPayment(PaymentMethod.VNPAY, "VNPAY-S201-EVIDENCE");
		Refund refund = refundRepository.saveAndFlush(Refund.createPending(
				payment,
				AMOUNT,
				"RF-S201-EVIDENCE",
				"Evidence constraint test",
				Instant.parse("2026-09-19T09:00:00Z")));

		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET status = 'REFUNDED' WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);

		refund.markRefunded(
				"VNPAY-ACK-S201",
				"VNPAY-REFUND-S201",
				"evidence://provider-response/S201",
				Instant.parse("2026-09-19T10:00:00Z"));
		Refund saved = refundRepository.saveAndFlush(refund);

		assertThat(saved.getStatus()).isEqualTo(RefundStatus.REFUNDED);
		assertThat(saved.getProviderReference()).isEqualTo("VNPAY-ACK-S201");
		assertThat(saved.getEvidenceReference()).isEqualTo("evidence://provider-response/S201");
		assertThat(paymentRepository.findById(payment.getId()).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PAID);
	}

	@Test
	void refundAmountsMustBePositiveWholeVndAndNotExceedOriginalPaidAmount() {
		Payment payment = paidPayment(PaymentMethod.VNPAY, "VNPAY-S201-AMOUNT");

		assertThatThrownBy(() -> Refund.createPending(
				payment,
				BigDecimal.ZERO,
				"RF-S201-ZERO",
				"zero",
				Instant.now()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("positive whole VND");
		assertThatThrownBy(() -> Refund.createPending(
				payment,
				new BigDecimal("-1"),
				"RF-S201-NEGATIVE",
				"negative",
				Instant.now()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("positive whole VND");
		assertThatThrownBy(() -> Refund.createPending(
				payment,
				new BigDecimal("1.50"),
				"RF-S201-FRACTION",
				"fraction",
				Instant.now()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("positive whole VND");
		assertThatThrownBy(() -> Refund.createPending(
				payment,
				new BigDecimal("500001"),
				"RF-S201-OVER",
				"over",
				Instant.now()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("cannot exceed");

		Refund refund = refundRepository.saveAndFlush(Refund.createPending(
				payment,
				new BigDecimal("250000"),
				"RF-S201-AMOUNT-VALID",
				"valid",
				Instant.now()));
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET amount = 0 WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE refunds SET amount = 500001 WHERE id = ?", refund.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> Payment.create(
				createBooking(),
				new BigDecimal("100000.50"),
				PaymentMethod.VNPAY,
				"PAY-S201-FRACTIONAL"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("whole VND");
		Payment pending = pendingPayment(PaymentMethod.VNPAY);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE payments SET amount = 100000.50 WHERE id = ?", pending.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void stalePaymentAndRefundWritersCannotSilentlyOverwriteEachOther() {
		Payment payment = pendingPayment(PaymentMethod.VNPAY);
		assertPaymentOptimisticLock(payment.getId());

		Payment paid = paidPayment(PaymentMethod.VNPAY, "VNPAY-S201-CONCURRENT-REFUND");
		Refund refund = refundRepository.saveAndFlush(Refund.createPending(
				paid,
				new BigDecimal("100000"),
				"RF-S201-CONCURRENT",
				"concurrent",
				Instant.now()));
		assertRefundOptimisticLock(refund.getId());
	}

	@Test
	void cashPaymentStartsUnpaidAndCashRefundUsesEvidenceWithoutProviderFields() {
		Payment cash = pendingPayment(PaymentMethod.CASH);
		assertThat(cash.getStatus()).isEqualTo(PaymentStatus.UNPAID);
		assertThat(cash.getProvider()).isNull();

		cash.markPaid(null, Instant.parse("2026-09-19T08:00:00Z"));
		cash = paymentRepository.saveAndFlush(cash);
		Refund refund = Refund.createPending(
				cash,
				AMOUNT,
				"RF-S201-CASH",
				"cash refund",
				Instant.parse("2026-09-19T09:00:00Z"));
		refund.markRefunded(
				null,
				null,
				"cash-receipt://S201",
				Instant.parse("2026-09-19T10:00:00Z"));
		refund = refundRepository.saveAndFlush(refund);

		assertThat(refund.getStatus()).isEqualTo(RefundStatus.REFUNDED);
		assertThat(refund.getProviderReference()).isNull();
		assertThat(refund.getEvidenceReference()).isEqualTo("cash-receipt://S201");
	}

	private void assertPaymentOptimisticLock(Long paymentId) {
		var firstManager = entityManagerFactory.createEntityManager();
		var staleManager = entityManagerFactory.createEntityManager();
		try {
			firstManager.getTransaction().begin();
			staleManager.getTransaction().begin();
			Payment first = firstManager.find(Payment.class, paymentId);
			Payment stale = staleManager.find(Payment.class, paymentId);
			first.markFailed("TX-FIRST", "confirmed failure");
			stale.markPaid("TX-STALE", Instant.now());
			firstManager.getTransaction().commit();

			assertThatThrownBy(staleManager.getTransaction()::commit)
					.isInstanceOf(jakarta.persistence.RollbackException.class)
					.hasCauseInstanceOf(jakarta.persistence.OptimisticLockException.class);
		}
		finally {
			rollbackIfActive(firstManager);
			rollbackIfActive(staleManager);
			firstManager.close();
			staleManager.close();
		}
		Payment finalPayment = paymentRepository.findById(paymentId).orElseThrow();
		assertThat(finalPayment.getStatus()).isEqualTo(PaymentStatus.FAILED);
		assertThat(finalPayment.getVersion()).isEqualTo(1);
	}

	private void assertRefundOptimisticLock(Long refundId) {
		var firstManager = entityManagerFactory.createEntityManager();
		var staleManager = entityManagerFactory.createEntityManager();
		try {
			firstManager.getTransaction().begin();
			staleManager.getTransaction().begin();
			Refund first = firstManager.find(Refund.class, refundId);
			Refund stale = staleManager.find(Refund.class, refundId);
			first.markFailed("provider rejected");
			stale.markNeedsReview("unknown outcome");
			firstManager.getTransaction().commit();

			assertThatThrownBy(staleManager.getTransaction()::commit)
					.isInstanceOf(jakarta.persistence.RollbackException.class)
					.hasCauseInstanceOf(jakarta.persistence.OptimisticLockException.class);
		}
		finally {
			rollbackIfActive(firstManager);
			rollbackIfActive(staleManager);
			firstManager.close();
			staleManager.close();
		}
		Refund finalRefund = refundRepository.findById(refundId).orElseThrow();
		assertThat(finalRefund.getStatus()).isEqualTo(RefundStatus.REFUND_FAILED);
		assertThat(finalRefund.getVersion()).isEqualTo(1);
	}

	private void rollbackIfActive(jakarta.persistence.EntityManager entityManager) {
		if (entityManager.getTransaction().isActive()) {
			entityManager.getTransaction().rollback();
		}
	}

	private Payment paidPayment(PaymentMethod method, String transactionId) {
		Payment payment = pendingPayment(method);
		payment.markPaid(transactionId, Instant.parse("2026-09-19T08:00:00Z"));
		return paymentRepository.saveAndFlush(payment);
	}

	private Payment pendingPayment(PaymentMethod method) {
		Booking booking = createBooking();
		return paymentRepository.saveAndFlush(Payment.create(
				booking,
				AMOUNT,
				method,
				"PAY-S201-" + booking.getId()));
	}

	private Booking createBooking() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = userRepository.saveAndFlush(User.createCustomer(
				"owner-" + suffix + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Owner"));
		owner.changeRole(com.footballbooking.user.domain.UserRole.OWNER);
		owner = userRepository.saveAndFlush(owner);
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"customer-" + suffix + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Customer"));
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				"S2 Stadium " + suffix,
				null,
				"1 Ledger Street",
				"Ward 1",
				"District 1",
				"Ho Chi Minh City",
				"+84901234567",
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"S2 Field " + suffix,
				FieldType.FIVE_A_SIDE,
				"Grass",
				null));
		return bookingRepository.saveAndFlush(Booking.createLegacySnapshot(
				"BK-S201-" + suffix,
				customer,
				field,
				LocalDate.of(2026, 10, 1),
				LocalTime.of(8, 0),
				LocalTime.of(9, 0),
				AMOUNT,
				AMOUNT,
				Instant.now(),
				"Customer",
				"+84901234567",
				null));
	}

	private void cleanDatabase() {
		refundRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}
}
