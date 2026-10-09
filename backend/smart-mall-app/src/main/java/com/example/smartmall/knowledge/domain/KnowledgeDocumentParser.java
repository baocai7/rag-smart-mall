package com.example.smartmall.knowledge.domain;

import java.nio.file.Path;

public interface KnowledgeDocumentParser {

    ParsedKnowledgeDocument parse(Path path, String extension);
}
