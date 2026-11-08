package com.gestionfinanzas.backend.category;

public class DuplicateCategoryException extends RuntimeException {

    public DuplicateCategoryException(String name) {
        super("La categoría ya existe: " + name);
    }
}
