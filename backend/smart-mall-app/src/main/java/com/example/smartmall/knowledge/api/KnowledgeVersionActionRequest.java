package com.example.smartmall.knowledge.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record KnowledgeVersionActionRequest(@NotNull @Min(0) Integer expectedSourceVersion) { }
