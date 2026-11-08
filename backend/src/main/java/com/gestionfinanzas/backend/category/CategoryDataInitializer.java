package com.gestionfinanzas.backend.category;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class CategoryDataInitializer implements CommandLineRunner {

    private final CategoryService service;

    public CategoryDataInitializer(CategoryService service) {
        this.service = service;
    }

    @Override
    public void run(String... args) {
        service.seedDefaults();
    }
}
