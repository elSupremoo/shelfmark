package dev.supreme.shelfmark;

import org.springframework.boot.SpringApplication;

public class TestShelfmarkApplication {

	public static void main(String[] args) {
		SpringApplication.from(ShelfmarkApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
