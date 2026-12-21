package dev.supreme.shelfmark;

import org.springframework.boot.SpringApplication;

/** Runs the app against a throwaway PostgreSQL container. Needs Docker. */
public class TestShelfmarkApplication {

	public static void main(String[] args) {
		SpringApplication.from(ShelfmarkApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
