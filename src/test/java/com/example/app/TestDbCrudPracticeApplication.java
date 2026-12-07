package com.example.app;

import org.springframework.boot.SpringApplication;

public class TestDbCrudPracticeApplication {

	public static void main(String[] args) {
		SpringApplication.from(DbCrudPracticeApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
