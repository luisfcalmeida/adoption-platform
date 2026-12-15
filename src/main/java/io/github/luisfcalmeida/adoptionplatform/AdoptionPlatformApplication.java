package io.github.luisfcalmeida.adoptionplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AdoptionPlatformApplication {

	public static void main(String[] args) {
		SpringApplication.run(AdoptionPlatformApplication.class, args);
	}

}
