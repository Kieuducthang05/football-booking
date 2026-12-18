package com.footballbooking.demo;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
public class DemoSafetyConfiguration {
    @Bean
    static BeanFactoryPostProcessor demoProfileGuard(Environment env) {
        DemoIsolation.validate(env);
        return factory -> {};
    }
}
