package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import com.footballbooking.payment.infrastructure.vnpay.VnPayPaymentGateway;
import com.footballbooking.payment.infrastructure.vnpay.VnPayProperties;

class VnPayConfigurationTests {

	private MockEnvironment environment() throws IOException {
		var env = new MockEnvironment()
				.withProperty("VNPAY_CONTRACT_VERSION", "2.1.0")
				.withProperty("VNPAY_TMN_CODE", "FIXTURE1")
				.withProperty("VNPAY_HASH_SECRET", "synthetic-only")
				.withProperty("VNPAY_PAYMENT_URL", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html")
				.withProperty("VNPAY_RETURN_URL", "https://merchant.test/api/payments/vnpay/return")
				.withProperty("VNPAY_IPN_URL", "https://merchant.test/api/payments/vnpay/ipn")
				.withProperty("VNPAY_CURRENCY", "VND")
				.withProperty("VNPAY_RESPONSE_SUCCESS_CODE", "01")
				.withProperty("VNPAY_TRANSACTION_SUCCESS_CODE", "02")
				.withProperty("VNPAY_ORDER_TYPE", "other")
				.withProperty("VNPAY_LOCALE", "vn")
				.withProperty("VNPAY_CHECKOUT_DURATION", "10m");
		env.setActiveProfiles("prod");
		for (String file : new String[]{"application-prod.yaml", "application.yaml"}) {
			new YamlPropertySourceLoader().load(file, new ClassPathResource(file))
					.forEach(env.getPropertySources()::addLast);
		}
		return env;
	}

	private VnPayProperties bind(MockEnvironment env) {
		return Binder.get(env).bind("app.payment.vnpay", VnPayProperties.class).get();
	}

	@Test
	void bindsMerchantSettingsFromApplicationYaml() throws IOException {
		var env = environment();
		var properties = bind(env);
		new VnPayPaymentGateway(properties);
		assertThat(properties.tmnCode()).isEqualTo("FIXTURE1");
		assertThat(properties.hashSecret().equals("synthetic-only")).isTrue();
		assertThat(properties.responseSuccessCode()).isEqualTo("01");
		assertThat(properties.transactionSuccessCode()).isEqualTo("02");
		assertThat(properties.orderType()).isEqualTo("other");
		assertThat(properties.locale()).isEqualTo("vn");
		assertThat(properties.checkoutDuration()).isEqualTo(Duration.ofMinutes(10));
		assertThat(properties.rawEvidenceRetention()).isEqualTo(Duration.ofDays(180));
	}

	@Test
	void rejectsEachMissingEnvironmentBindingEvenWithoutCompose() throws IOException {
		for (String suffix : new String[]{"CONTRACT_VERSION", "TMN_CODE", "HASH_SECRET", "PAYMENT_URL",
				"RETURN_URL", "IPN_URL", "CURRENCY", "RESPONSE_SUCCESS_CODE", "TRANSACTION_SUCCESS_CODE",
				"ORDER_TYPE", "LOCALE", "CHECKOUT_DURATION"}) {
			var env = environment();
			var source = (org.springframework.mock.env.MockPropertySource) env.getPropertySources()
					.get(org.springframework.mock.env.MockPropertySource.MOCK_PROPERTIES_PROPERTY_SOURCE_NAME);
			String key = "VNPAY_" + suffix;
			source.getSource().remove(key);
			assertThat(env.containsProperty(key)).isFalse();
			assertThatThrownBy(() -> new VnPayPaymentGateway(bind(env)))
					.as("missing %s", key)
					.isInstanceOfAny(IllegalStateException.class, org.springframework.boot.context.properties.bind.BindException.class)
					.hasMessageNotContaining("synthetic-only");
		}
	}

	@Test
	void rejectsLivePaymentAndUnsafeOrSwappedCallbackEndpointsWithoutEchoingInput() throws IOException {
		reject("VNPAY_PAYMENT_URL", "https://live.example/paymentv2/vpcpay.html");
		reject("VNPAY_PAYMENT_URL", "https://sandbox.vnpayment.vn/other");
		reject("VNPAY_IPN_URL", "https://merchant.test/api/payments/vnpay/return");
		for (String origin : new String[]{"http://merchant.test", "https://user@merchant.test",
				"https://bad host", "https://merchant.test:65536", "https://merchant.test/..", "https://",
				"https://localhost", "https://localhost.", "https://merchant.LOCALHOST",
				"https://127.0.0.1", "https://[::1]", "https://backend"}) {
			reject("VNPAY_RETURN_URL", origin + "/api/payments/vnpay/return");
		}
		reject("VNPAY_IPN_URL", "https://merchant.test/api/payments/vnpay/ipn?private");
		reject("VNPAY_IPN_URL", "https://merchant.test/api/payments/vnpay/ipn#private");
	}

	@Test
	void rejectsBlankUnresolvedAndInvalidValues() throws IOException {
		reject("VNPAY_TMN_CODE", "${UNSET_TERMINAL}");
		reject("VNPAY_HASH_SECRET", " ");
		reject("VNPAY_CURRENCY", "vnd");
		reject("VNPAY_RESPONSE_SUCCESS_CODE", " 00");
		reject("VNPAY_CHECKOUT_DURATION", "0m");
		reject("VNPAY_CHECKOUT_DURATION", "-1s");
	}

	private void reject(String key, String value) throws IOException {
		var properties = bind(environment().withProperty(key, value));
		assertThatThrownBy(() -> new VnPayPaymentGateway(properties))
				.isInstanceOf(IllegalStateException.class)
				.hasNoCause()
				.hasMessageNotContaining("synthetic-only")
				.hasMessageNotContaining("private")
				.hasMessageNotContaining("merchant.test")
				.hasMessageNotContaining("bad host");
	}
}
