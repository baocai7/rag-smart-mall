package com.example.smartmall.ai.domain;

public record ModelProfile(long id, String profileCode, String provider, String capability,
        String modelName, String baseUrlConfigKey, Integer embeddingDims, Integer contextWindow,
        String optionsJson, String status, int version) { }
