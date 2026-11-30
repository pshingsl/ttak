package com.ttak;

import org.springframework.boot.SpringApplication;

public class TestTtakApplication {

	public static void main(String[] args) {
		SpringApplication.from(TtakApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
