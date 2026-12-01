package com.gestionfinanzas.backend.category;

import com.gestionfinanzas.backend.config.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<CategoryDtos.Response> findAll(@AuthenticationPrincipal Jwt jwt) {
        return service.findAll(CurrentUser.id(jwt));
    }

    @PostMapping
    public ResponseEntity<CategoryDtos.Response> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CategoryDtos.CreateRequest request) {
        CategoryDtos.Response response = service.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/categories/" + response.id())).body(response);
    }
}
