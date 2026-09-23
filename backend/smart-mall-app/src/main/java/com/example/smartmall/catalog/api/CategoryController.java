package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CategoryTreeService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/categories")
public class CategoryController {

    private final CategoryTreeService categoryTreeService;

    public CategoryController(CategoryTreeService categoryTreeService) {
        this.categoryTreeService = categoryTreeService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getTree() {
        List<CategoryResponse> response = categoryTreeService.getTree().stream()
                .map(CategoryResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
