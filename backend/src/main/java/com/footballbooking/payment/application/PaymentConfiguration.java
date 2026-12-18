package com.footballbooking.payment.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import com.footballbooking.payment.infrastructure.vnpay.VnPayProperties;

@Configuration
@EnableConfigurationProperties(VnPayProperties.class)
@org.springframework.context.annotation.Profile("!demo")
class PaymentConfiguration {
}
