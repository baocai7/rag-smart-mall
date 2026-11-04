package com.example.smartmall.test;

import java.util.List;

/** Synthetic historical values, independent of the production public vocabulary. */
public final class KnowledgeFailureFixtures {
    private KnowledgeFailureFixtures(){}
    public static final String DIAGNOSTIC="synthetic-private-diagnostic jdbc:mysql://synthetic.invalid/db object=synthetic-private-key authorization=synthetic-secret trace=synthetic-internal-trace";
    public record Failure(String storedCode,String publicCode,String publicMessage){}
    public static List<Failure> known(){return List.of(
        known("DOCUMENT_PARSE_FAILED","Knowledge document could not be parsed."),
        known("DOCUMENT_NEEDS_REVIEW","Knowledge document requires manual review."),
        known("UNSUPPORTED_DOCUMENT","Knowledge document format is unsupported."),
        known("DOCUMENT_SIZE_LIMIT","Knowledge document exceeds the size limit."),
        known("DOCUMENT_TYPE_MISMATCH","Knowledge document type could not be verified."),
        known("DOCUMENT_PAGE_LIMIT","Knowledge document exceeds the page limit."),
        known("DOCUMENT_CHARACTER_LIMIT","Knowledge document exceeds the character limit."),
        known("KNOWLEDGE_INDEX_TIMEOUT","Knowledge indexing timed out."),
        known("MODEL_DAILY_CALL_LIMIT","The daily model call limit has been reached."),
        known("MODEL_QUOTA_EXHAUSTED","The model quota has been exhausted."),
        known("EMBEDDING_DIMENSION_MISMATCH","Embedding dimensions do not match the index."),
        known("EMBEDDING_UNAVAILABLE","Embedding service is currently unavailable."),
        known("KNOWLEDGE_DEPENDENCY_UNAVAILABLE","Knowledge indexing dependencies are currently unavailable."),
        known("KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed."),
        known("KNOWLEDGE_LEASE_EXPIRED","Knowledge index worker lease expired and the retry budget is exhausted."),
        known("DOCUMENT_READ_FAILED","Knowledge document could not be read."),
        known("KNOWLEDGE_FILE_UNAVAILABLE","Knowledge file is currently unavailable."),
        known("KNOWLEDGE_FILE_INVALID","Knowledge file metadata is invalid."),
        known("KNOWLEDGE_FILE_MISMATCH","Knowledge file does not match its metadata."),
        known("KNOWLEDGE_INLINE_CONTENT_INVALID","Inline knowledge content could not be verified."),
        known("KNOWLEDGE_SOURCE_DISABLED","Knowledge source is disabled."));}
    private static Failure known(String code,String message){return new Failure(code,code,message);}
    public static List<Failure> unknown(){return List.of("SYNTHETIC_PROVIDER_FAILURE","document_parse_failed"," DOCUMENT_PARSE_FAILED","DOCUMENT_PARSE_FAILED ","DOCUMENT_PARSE_FAILED\nsynthetic",""," ","provider=https://synthetic.invalid/token").stream().map(code->new Failure(code,"KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed.")).toList();}
}
