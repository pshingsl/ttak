package com.ttak;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TtakApplication {

	public static void main(String[] args) {
		SpringApplication.run(TtakApplication.class, args);
	}

}
