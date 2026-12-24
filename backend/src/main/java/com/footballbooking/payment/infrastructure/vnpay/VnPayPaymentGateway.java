package com.footballbooking.payment.infrastructure.vnpay;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.footballbooking.payment.application.GatewayCheckout;
import com.footballbooking.payment.application.GatewayObservation;
import com.footballbooking.payment.application.PaymentGateway;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.ProviderEventResult;

@Component
@org.springframework.context.annotation.Profile("!demo")
public class VnPayPaymentGateway implements PaymentGateway {

	static final String SUPPORTED_CONTRACT_VERSION = "2.1.0";
	private static final String HMAC_ALGORITHM = "HmacSHA512";
	private static final ZoneId VNPAY_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final DateTimeFormatter VNPAY_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
	private static final int MAX_RAW_EVIDENCE_BYTES = 32_768;
	private static final Predicate<String> SIGNED_PARAMETER = key -> key.startsWith("vnp_")
			&& !key.equals("vnp_SecureHash")
			&& !key.equals("vnp_SecureHashType");

	private final VnPayProperties properties;
	private final byte[] secret;
	private final String merchantAccountFingerprint;

	public VnPayPaymentGateway(VnPayProperties properties) {
		this.properties = Objects.requireNonNull(properties, "properties");
		validateConfiguration(properties);
		this.secret = properties.hashSecret().getBytes(StandardCharsets.UTF_8).clone();
		this.merchantAccountFingerprint = sha256(properties.tmnCode());
	}

	@Override
	public PaymentProvider provider() {
		return PaymentProvider.VNPAY;
	}

	@Override
	public GatewayCheckout createCheckout(PaymentAttempt attempt) {
		if (attempt.getProvider() != PaymentProvider.VNPAY
				|| !merchantAccountFingerprint.equals(attempt.getMerchantAccountFingerprint())) {
			throw new IllegalArgumentException("Payment attempt does not belong to the configured VNPay merchant");
		}
		TreeMap<String, String> parameters = new TreeMap<>();
		parameters.put("vnp_Version", properties.contractVersion());
		parameters.put("vnp_Command", "pay");
		parameters.put("vnp_TmnCode", properties.tmnCode());
		parameters.put("vnp_Amount", encodeAmount(attempt.getExpectedAmount()));
		parameters.put("vnp_CurrCode", attempt.getCurrency());
		parameters.put("vnp_TxnRef", attempt.getMerchantTransactionReference());
		parameters.put("vnp_OrderInfo", "Thanh toan " + attempt.getPayment().getPaymentReference());
		parameters.put("vnp_OrderType", properties.orderType());
		parameters.put("vnp_Locale", properties.locale());
		parameters.put("vnp_ReturnUrl", properties.returnUrl());
		parameters.put("vnp_IpAddr", attempt.getRequestIpAddress());
		parameters.put("vnp_CreateDate", VNPAY_TIMESTAMP.format(attempt.getRequestCreatedAt().atZone(VNPAY_ZONE)));
		parameters.put("vnp_ExpireDate", VNPAY_TIMESTAMP.format(attempt.getRequestExpiresAt().atZone(VNPAY_ZONE)));

		String canonical = canonicalize(parameters);
		return new GatewayCheckout(
				properties.paymentUrl() + "?" + canonical + "&vnp_SecureHash=" + hmacSha512(canonical));
	}

	@Override
	public GatewayObservation inspectObservation(Map<String, String> parameters) {
		TreeMap<String, String> safe = normalizedParameters(parameters);
		String canonical = canonicalize(safe.entrySet().stream()
				.filter(entry -> SIGNED_PARAMETER.test(entry.getKey()))
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
		String payloadHash = sha256(canonical);
		String suppliedHash = safe.get("vnp_SecureHash");
		boolean signatureVerified = constantTimeEquals(hmacSha512(canonical), suppliedHash);
		String suppliedMerchant = safe.get("vnp_TmnCode");
		boolean merchantMatches = suppliedMerchant != null
				&& MessageDigest.isEqual(
						merchantAccountFingerprint.getBytes(StandardCharsets.US_ASCII),
						sha256(suppliedMerchant).getBytes(StandardCharsets.US_ASCII));

		try {
			String reference = required(safe, "vnp_TxnRef", 100);
			String transactionId = required(safe, "vnp_TransactionNo", 128);
			String responseCode = required(safe, "vnp_ResponseCode", 20);
			String transactionStatus = required(safe, "vnp_TransactionStatus", 20);
			BigDecimal amount = decodeAmount(required(safe, "vnp_Amount", 12));
			String currency = safe.getOrDefault("vnp_CurrCode", properties.currency());
			if (currency.length() != 3) {
				throw new IllegalArgumentException("INVALID_CURRENCY");
			}
			String payDate = optional(safe.get("vnp_PayDate"), 14);
			ProviderEventResult result = properties.responseSuccessCode().equals(responseCode)
					&& properties.transactionSuccessCode().equals(transactionStatus)
						? ProviderEventResult.SUCCESS
						: ProviderEventResult.NON_SUCCESS;
			return new GatewayObservation(
					true,
					signatureVerified,
					merchantMatches,
					suppliedMerchant == null ? null : sha256(suppliedMerchant),
					reference,
					transactionId,
					payDate,
					amount,
					currency,
					responseCode,
					transactionStatus,
					result,
					canonical,
					payloadHash,
					null);
		}
		catch (IllegalArgumentException exception) {
			return new GatewayObservation(
					false,
					signatureVerified,
					merchantMatches,
					suppliedMerchant == null ? null : sha256(suppliedMerchant),
					safe.get("vnp_TxnRef"),
					safe.get("vnp_TransactionNo"),
					safe.get("vnp_PayDate"),
					null,
					safe.get("vnp_CurrCode"),
					safe.get("vnp_ResponseCode"),
					safe.get("vnp_TransactionStatus"),
					ProviderEventResult.UNKNOWN,
					canonical,
					payloadHash,
					"MALFORMED_PROVIDER_PAYLOAD");
		}
	}

	@Override
	public String redactRawEvidence(Map<String, String> parameters) {
		String redacted = normalizedParameters(parameters).entrySet().stream()
				.map(entry -> jsonString(entry.getKey()) + ":" + jsonString(isCredentialField(entry.getKey())
						? "[REDACTED]"
						: entry.getValue()))
				.collect(Collectors.joining(",", "{", "}"));
		if (redacted.getBytes(StandardCharsets.UTF_8).length > MAX_RAW_EVIDENCE_BYTES) {
			throw new IllegalArgumentException("Provider payload exceeds the retained evidence limit");
		}
		return redacted;
	}

	@Override
	public String rawEvidenceHash(Map<String, String> parameters) {
		return sha256(normalizedParameters(parameters).entrySet().stream()
				.map(entry -> entry.getKey() + "\u0000" + entry.getValue())
				.collect(Collectors.joining("\u0001")));
	}

	@Override
	public String merchantAccountFingerprint() {
		return merchantAccountFingerprint;
	}

	@Override
	public Duration checkoutDuration() {
		return properties.checkoutDuration();
	}

	@Override
	public Duration rawEvidenceRetention() {
		return properties.rawEvidenceRetention();
	}

	private TreeMap<String, String> normalizedParameters(Map<String, String> parameters) {
		TreeMap<String, String> normalized = new TreeMap<>();
		if (parameters == null) {
			return normalized;
		}
		parameters.forEach((key, value) -> {
			if (key != null && key.startsWith("vnp_") && value != null && !value.isEmpty()) {
				normalized.put(key, value);
			}
		});
		return normalized;
	}

	private String canonicalize(Map<String, String> parameters) {
		return new TreeMap<>(parameters).entrySet().stream()
				.filter(entry -> entry.getValue() != null && !entry.getValue().isEmpty())
				.map(entry -> urlEncode(entry.getKey()) + "=" + urlEncode(entry.getValue()))
				.collect(Collectors.joining("&"));
	}

	private String hmacSha512(String payload) {
		try {
			Mac mac = Mac.getInstance(HMAC_ALGORITHM);
			mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
			return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Required VNPay HMAC algorithm is unavailable", exception);
		}
	}

	private boolean constantTimeEquals(String expected, String supplied) {
		if (supplied == null || supplied.length() != expected.length()) {
			return false;
		}
		return MessageDigest.isEqual(
				expected.getBytes(StandardCharsets.US_ASCII),
				supplied.toLowerCase().getBytes(StandardCharsets.US_ASCII));
	}

	private String encodeAmount(BigDecimal amount) {
		return amount.toBigIntegerExact().multiply(BigInteger.valueOf(100)).toString();
	}

	private BigDecimal decodeAmount(String encoded) {
		BigInteger raw = new BigInteger(encoded);
		BigInteger[] division = raw.divideAndRemainder(BigInteger.valueOf(100));
		if (raw.signum() < 0 || division[1].signum() != 0) {
			throw new IllegalArgumentException("INVALID_AMOUNT");
		}
		return new BigDecimal(division[0]);
	}

	private static String required(Map<String, String> values, String key, int maxLength) {
		String value = values.get(key);
		if (value == null || value.isBlank() || value.length() > maxLength) {
			throw new IllegalArgumentException("MISSING_OR_INVALID_" + key);
		}
		return value;
	}

	private static String optional(String value, int maxLength) {
		if (value == null) {
			return null;
		}
		if (value.length() > maxLength) {
			throw new IllegalArgumentException("INVALID_OPTIONAL_FIELD");
		}
		return value;
	}

	private static String urlEncode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Required SHA-256 algorithm is unavailable", exception);
		}
	}

	private static boolean isCredentialField(String key) {
		return key.equals("vnp_SecureHash")
				|| key.equals("vnp_SecureHashType")
				|| key.equals("vnp_TmnCode");
	}

	private static String jsonString(String value) {
		return "\"" + value
				.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("\r", "\\r")
				.replace("\n", "\\n")
				.replace("\u001f", "\\u001f") + "\"";
	}

	private static void validateConfiguration(VnPayProperties properties) {
		if (!SUPPORTED_CONTRACT_VERSION.equals(properties.contractVersion())) {
			throw new IllegalStateException("Unsupported VNPay merchant contract version");
		}
		requireConfigured(properties.tmnCode(), "VNPay terminal code");
		requireConfigured(properties.hashSecret(), "VNPay signing secret");
		// DF-01 is Sandbox-only. No fallback or switch to a live payment endpoint.
		if (!"https://sandbox.vnpayment.vn/paymentv2/vpcpay.html".equals(properties.paymentUrl())) {
			throw new IllegalStateException("Unsupported VNPay Sandbox payment endpoint");
		}
		validateCallback(properties.returnUrl(), "/api/payments/vnpay/return");
		validateCallback(properties.ipnUrl(), "/api/payments/vnpay/ipn");
		if (!"VND".equals(properties.currency())) {
			throw new IllegalStateException("VNPay merchant currency must be VND");
		}
		requireConfigured(properties.responseSuccessCode(), "VNPay response success code");
		requireConfigured(properties.transactionSuccessCode(), "VNPay transaction success code");
		requireConfigured(properties.orderType(), "VNPay order type");
		requireConfigured(properties.locale(), "VNPay locale");
		if (properties.checkoutDuration() == null || properties.checkoutDuration().isNegative()
				|| properties.checkoutDuration().isZero()) {
			throw new IllegalStateException("VNPay checkout duration must be positive");
		}
		if (!Duration.ofDays(180).equals(properties.rawEvidenceRetention())) {
			throw new IllegalStateException("VNPay raw evidence retention must be exactly 180 days");
		}
	}

	private static void requireConfigured(String value, String name) {
		if (value == null || value.isBlank() || value.contains("${") || !value.equals(value.strip())) {
			throw new IllegalStateException(name + " must be supplied by secure server configuration");
		}
	}

	private static void validateCallback(String value, String path) {
		requireConfigured(value, "VNPay callback");
		try {
			URI uri = URI.create(value);
			if ("https".equals(uri.getScheme()) && isCallbackDomain(uri.getHost())
					&& uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
					&& uri.getPort() != 0 && uri.getPort() <= 65535 && !uri.getRawAuthority().endsWith(":")
					&& path.equals(uri.getRawPath())) {
				return;
			}
		}
		catch (IllegalArgumentException ignored) {
			// URI parsing exceptions include the supplied value. Do not propagate it.
		}
		throw new IllegalStateException("Expected registered VNPay HTTPS endpoint for " + path);
	}

	private static boolean isCallbackDomain(String host) {
		// URI has already parsed the DNS labels. Refuse IP literals and local-only names
		// even when starting the application without the Compose preflight.
		return host != null && host.indexOf('.') > 0 && !host.endsWith(".")
				&& !host.contains(":") && !host.matches("[0-9.]+")
				&& !host.toLowerCase(java.util.Locale.ROOT).endsWith(".localhost");
	}
}
