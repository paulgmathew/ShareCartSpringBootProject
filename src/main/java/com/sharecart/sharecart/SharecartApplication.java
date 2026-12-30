package com.sharecart.sharecart;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SharecartApplication {

	public static void main(String[] args) {
		SpringApplication.run(SharecartApplication.class, args);
	}

}
