package com.gestionfinanzas.backend.category;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class CategoryDtos {

    private CategoryDtos() {
    }

    public record CreateRequest(
            @NotNull UUID userId,
            @jakarta.validation.constraints.NotBlank @Size(max = 80) String name) {
    }

    public record Response(UUID id, String name, boolean defaultCategory) {

        static Response from(Category category) {
            return new Response(category.getId(), category.getName(), category.isDefaultCategory());
        }
    }
}
