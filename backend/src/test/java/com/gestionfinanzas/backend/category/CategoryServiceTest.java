package com.gestionfinanzas.backend.category;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository repository;

    @Test
    void findAllMapsRepositoryCategories() {
        UUID userId = UUID.randomUUID();
        Category category = new Category(null, "Coche", true);
        when(repository.findByDefaultCategoryTrueOrUserIdOrderByNameAsc(userId)).thenReturn(List.of(category));

        List<CategoryDtos.Response> result = new CategoryService(repository).findAll(userId);

        assertEquals(1, result.size());
        assertEquals("Coche", result.getFirst().name());
        assertEquals(true, result.getFirst().defaultCategory());
    }

    @Test
    void createTrimsNameAndSavesCustomCategory() {
        UUID userId = UUID.randomUUID();
        when(repository.existsByNameIgnoreCaseAndUserId("Ocio", userId)).thenReturn(false);
        when(repository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryDtos.Response result = new CategoryService(repository)
                .create(new CategoryDtos.CreateRequest(userId, "  Ocio  "));

        assertEquals("Ocio", result.name());
        assertEquals(false, result.defaultCategory());
        verify(repository).save(any(Category.class));
    }

    @Test
    void createRejectsDuplicateCategory() {
        UUID userId = UUID.randomUUID();
        when(repository.existsByNameIgnoreCaseAndUserId("Ocio", userId)).thenReturn(true);

        DuplicateCategoryException exception = assertThrows(DuplicateCategoryException.class,
                () -> new CategoryService(repository)
                        .create(new CategoryDtos.CreateRequest(userId, " Ocio ")));

        assertEquals("La categoría ya existe: Ocio", exception.getMessage());
        verify(repository, never()).save(any(Category.class));
    }

    @Test
    void seedDefaultsOnlySavesMissingCategories() {
        when(repository.existsByNameIgnoreCaseAndUserId(any(), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(false, true, true, true, true, true, true);
        when(repository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new CategoryService(repository).seedDefaults();

        verify(repository).save(any(Category.class));
    }
}