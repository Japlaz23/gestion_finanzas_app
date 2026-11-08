package com.gestionfinanzas.backend.category;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private static final List<String> DEFAULT_CATEGORIES = List.of(
            "Coche", "Facturas", "Gasolina", "Alimentación", "Ocio", "Electrónicos", "Otros");

    private final CategoryRepository repository;

    public CategoryService(CategoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CategoryDtos.Response> findAll(UUID userId) {
        return repository.findByDefaultCategoryTrueOrUserIdOrderByNameAsc(userId)
                .stream().map(CategoryDtos.Response::from).toList();
    }

    @Transactional
    public CategoryDtos.Response create(CategoryDtos.CreateRequest request) {
        String name = request.name().trim();
        if (repository.existsByNameIgnoreCaseAndUserId(name, request.userId())) {
            throw new DuplicateCategoryException(name);
        }
        return CategoryDtos.Response.from(repository.save(new Category(request.userId(), name, false)));
    }

    @Transactional
    public void seedDefaults() {
        for (String name : DEFAULT_CATEGORIES) {
            if (!repository.existsByNameIgnoreCaseAndUserId(name, null)) {
                repository.save(new Category(null, name, true));
            }
        }
    }
}
