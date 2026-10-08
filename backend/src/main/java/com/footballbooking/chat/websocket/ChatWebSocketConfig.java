package com.footballbooking.chat.websocket;

import org.springframework.context.annotation.Bean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.footballbooking.chat.application.ChatProperties;

@Configuration
@EnableWebSocketMessageBroker
@EnableConfigurationProperties(ChatTransportSecurityProperties.class)
public class ChatWebSocketConfig implements WebSocketMessageBrokerConfigurer {

	private final ChatProperties properties;
	private final JwtStompAuthenticationInterceptor authenticationInterceptor;
	private final ChatMessageAuthorizationInterceptor authorizationInterceptor;
	private final ThreadPoolTaskScheduler chatBrokerTaskScheduler;
	private final ChatSessionSecurityService sessionSecurity;
	private final ChatInboundTrafficInterceptor trafficInterceptor;

	public ChatWebSocketConfig(
			ChatProperties properties,
			JwtStompAuthenticationInterceptor authenticationInterceptor,
			ChatMessageAuthorizationInterceptor authorizationInterceptor,
			ThreadPoolTaskScheduler chatBrokerTaskScheduler,
			ChatSessionSecurityService sessionSecurity,
			ChatInboundTrafficInterceptor trafficInterceptor) {
		this.properties = properties;
		this.authenticationInterceptor = authenticationInterceptor;
		this.authorizationInterceptor = authorizationInterceptor;
		this.chatBrokerTaskScheduler = chatBrokerTaskScheduler;
		this.sessionSecurity = sessionSecurity;
		this.trafficInterceptor = trafficInterceptor;
	}

	@Bean
	static ThreadPoolTaskScheduler chatBrokerTaskScheduler() {
		ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
		scheduler.setPoolSize(1);
		scheduler.setThreadNamePrefix("chat-broker-heartbeat-");
		scheduler.setRemoveOnCancelPolicy(true);
		return scheduler;
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws")
				.setAllowedOrigins(
						properties.websocket().allowedOrigins().toArray(String[]::new));
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.setApplicationDestinationPrefixes("/app");
		registry.setUserDestinationPrefix("/user");
		registry.enableSimpleBroker("/queue")
				.setHeartbeatValue(new long[] {
						properties.websocket().heartbeatSend().toMillis(),
						properties.websocket().heartbeatReceive().toMillis()
				})
				.setTaskScheduler(chatBrokerTaskScheduler);
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(trafficInterceptor, authenticationInterceptor, authorizationInterceptor);
	}

	@Override
	public void configureClientOutboundChannel(ChannelRegistration registration) {
		registration.interceptors(sessionSecurity);
	}

	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration
				.addDecoratorFactory(sessionSecurity::decorate)
				.setMessageSizeLimit(properties.websocket().messageSizeLimit())
				.setSendBufferSizeLimit(properties.websocket().sendBufferSizeLimit())
				.setSendTimeLimit(Math.toIntExact(
						properties.websocket().sendTimeLimit().toMillis()));
	}
}
