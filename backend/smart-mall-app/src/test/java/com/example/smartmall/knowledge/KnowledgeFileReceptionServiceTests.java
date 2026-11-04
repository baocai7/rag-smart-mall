package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.nio.file.Path;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class KnowledgeFileReceptionServiceTests {
    static final long SOURCE=9810001,FILE=9810002,ACTOR=9810003;
    final FileObjectStorageService storage=mock(FileObjectStorageService.class);
    final KnowledgeUploadRegistrationService registration=mock(KnowledgeUploadRegistrationService.class);
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(ACTOR,"PRODUCT_OPERATOR");
    final KnowledgeFileReceptionService service=new KnowledgeFileReceptionService(storage,registration,authorization,new TraceIdGenerator());
    KnowledgeUploadRegistrationService.Ticket ticket;
    @BeforeEach void setup(){
        when(authorization.requireManager()).thenReturn(actor);when(authorization.recheck(actor)).thenReturn(actor);
        when(storage.nextId()).thenReturn(FILE);when(storage.bucket()).thenReturn("synthetic-unit");
        when(registration.stage(eq(SOURCE),eq(actor),any(),anyString())).thenAnswer(i -> {
            ticket=new KnowledgeUploadRegistrationService.Ticket(SOURCE,0,9810004,9810005,"KB-UNIT",i.getArgument(2),i.getArgument(3));return ticket;
        });
        when(registration.register(any(),eq(actor))).thenAnswer(i -> result());
        when(registration.abandon(any())).thenReturn(true);
    }
    @Test void acceptsPdfAndStagesBeforeStorageThenRegisters(){
        var result=service.receive(SOURCE,pdf());assertThat(result.fileId()).isEqualTo(FILE);assertThat(result.status()).isEqualTo("PENDING");
        assertThat(ticket.file().actorId()).isEqualTo(ACTOR);assertThat(ticket.file().originalName()).isEqualTo("guide.pdf");
        var order=inOrder(registration,storage);order.verify(registration).stage(eq(SOURCE),eq(actor),any(),anyString());
        order.verify(storage).put(anyString(),any(Path.class),eq("application/pdf"));order.verify(registration).register(eq(ticket),eq(actor));
        verify(storage,never()).activate(anyLong());verify(storage,never()).delete(anyString());
    }
    @Test void storageFailureRetiresOnlyUnregisteredFileBeforeDeletion(){
        doThrow(new IllegalStateException("private storage response")).when(storage).put(anyString(),any(),anyString());
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        var order=inOrder(registration,storage);order.verify(registration).abandon(any());order.verify(storage).delete(anyString());
        verify(registration,never()).register(any(),any());
    }
    @Test void unsupportedExtensionStopsBeforeStaging(){
        expect(() -> service.receive(SOURCE,new MockMultipartFile("file","guide.exe","application/octet-stream",new byte[]{1})),ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(registration,never()).stage(anyLong(),any(),any(),anyString());verifyNoInteractions(authorization,storage);
    }
    @Test void missingSourceStopsBeforeReadingFile(){
        doThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge source was not found.")).when(registration).preflight(SOURCE,actor);
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(storage);
    }
    @Test void duplicateContentStopsBeforeStoragePut(){
        when(registration.stage(eq(SOURCE),eq(actor),any(),anyString())).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"Duplicate content."));
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.STATE_CONFLICT);verify(storage,never()).put(anyString(),any(),anyString());
    }
    @Test void confirmedCommitAfterLostAcknowledgementReturnsOriginalReceiptAndPreservesObject(){
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        when(registration.committed(any())).thenAnswer(i -> result());
        assertThat(service.receive(SOURCE,pdf()).versionId()).isEqualTo(9810004);
        verify(registration,never()).abandon(any());verify(storage,never()).delete(anyString());
    }
    @Test void unavailableCommitObservationNeverPermitsDeletion(){
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        when(registration.committed(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(registration,never()).abandon(any());verify(storage,never()).delete(anyString());
    }
    @Test void failedAbandonTransactionNeverPermitsDeletion(){
        doThrow(new IllegalStateException("private storage response")).when(storage).put(anyString(),any(),anyString());
        when(registration.abandon(any())).thenThrow(new org.springframework.transaction.TransactionSystemException("private failure commit"));
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(storage,never()).delete(anyString());
    }
    @Test void currentPermissionIsRequiredBeforeAnySourceOrStorageWork(){
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.ACCESS_DENIED);verifyNoInteractions(registration,storage);
    }
    @Test void emptyActualStreamIsRejectedEvenIfDeclaredSizeIsPositive()throws Exception {
        var file=mock(MultipartFile.class);when(file.getOriginalFilename()).thenReturn("guide.txt");when(file.getContentType()).thenReturn("text/plain");
        when(file.getSize()).thenReturn(1L);when(file.isEmpty()).thenReturn(false);when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));
        expect(() -> service.receive(SOURCE,file),ErrorCode.BUSINESS_RULE_VIOLATION);verifyNoInteractions(storage);
    }
    @Test void controlCharactersInFilenameAreRejectedBeforeStaging(){
        expect(() -> service.receive(SOURCE,new MockMultipartFile("file","guide\n.txt","text/plain",new byte[]{1})),ErrorCode.BUSINESS_RULE_VIOLATION);verifyNoInteractions(authorization,storage);
    }
    @Test void revokedPermissionAfterConfirmedCommitDoesNotDeleteRegisteredObject(){
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        when(registration.committed(any())).thenAnswer(i -> result());
        when(authorization.recheck(actor)).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.ACCESS_DENIED);verify(registration,never()).abandon(any());verify(storage,never()).delete(anyString());
    }
    KnowledgeFileReceptionResult result(){return new KnowledgeFileReceptionResult(SOURCE,9810004,3,FILE,9810005,"KB-UNIT","PENDING");}
    MockMultipartFile pdf(){return new MockMultipartFile("file","guide.pdf","application/pdf","%PDF-1.7\nsynthetic".getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private");}
}
