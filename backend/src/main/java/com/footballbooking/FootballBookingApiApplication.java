package com.footballbooking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FootballBookingApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(FootballBookingApiApplication.class, args);
	}

}
