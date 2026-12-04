package com.gurukul;

import org.springframework.boot.SpringApplication;

public class TestResourceServiceApplication {

	public static void main(String[] args) {
		SpringApplication.from(ResourceServiceApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
