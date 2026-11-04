package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionService;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
import com.example.smartmall.knowledge.application.KnowledgeUploadRegistrationService;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class KnowledgeFileReceptionParseAuthorityTests {
    final FileObjectStorageService storage = mock(FileObjectStorageService.class);
    final KnowledgeUploadRegistrationService registration = mock(KnowledgeUploadRegistrationService.class);
    final KnowledgeManagementAuthorization authorization = mock(KnowledgeManagementAuthorization.class);
    final KnowledgeFileReceptionService service = new KnowledgeFileReceptionService(storage, registration, authorization, new TraceIdGenerator());

    @Test void invalidSourceIdIsRejectedBeforeAuthorize() {
        expect(() -> service.receive(0, pdf()), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(authorization, registration, storage);
    }

    @Test void unsupportedExtensionIsRejectedBeforeAuthorize() {
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.exe", "application/octet-stream", new byte[] {1})),
                ErrorCode.BUSINESS_RULE_VIOLATION);
        verifyNoInteractions(authorization, registration, storage);
    }

    @Test void emptyFileIsRejectedBeforeAuthorize() {
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.txt", "text/plain", new byte[0])),
                ErrorCode.BUSINESS_RULE_VIOLATION);
        verifyNoInteractions(authorization, registration, storage);
    }

    @Test void mimeMismatchIsRejectedBeforeAuthorize() {
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.pdf", "text/plain", "%PDF-1.7".getBytes())),
                ErrorCode.BUSINESS_RULE_VIOLATION);
        verifyNoInteractions(authorization, registration, storage);
    }

    @Test void controlCharactersAreRejectedBeforeAuthorize() {
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide\n.txt", "text/plain", new byte[] {1})),
                ErrorCode.BUSINESS_RULE_VIOLATION);
        verifyNoInteractions(authorization, registration, storage);
    }

    @Test void missingPrincipalAfterValidFileIsUnauthorizedBeforePreflight() {
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        expect(() -> service.receive(9810001, pdf()), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(registration, storage);
    }

    @Test void deniedAfterValidFileDoesNotPreflight() {
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Denied"));
        expect(() -> service.receive(9810001, pdf()), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(registration, storage);
    }

    MockMultipartFile pdf() {
        return new MockMultipartFile("file", "guide.pdf", "application/pdf",
                "%PDF-1.7\nsynthetic".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
