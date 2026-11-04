package com.example.smartmall.search;
import static org.assertj.core.api.Assertions.*;import static org.mockito.ArgumentMatchers.*;import static org.mockito.Mockito.*;import static com.example.smartmall.search.ProductCleanupTestData.*;
import com.example.smartmall.search.application.*;import com.example.smartmall.search.domain.*;import com.example.smartmall.search.infrastructure.*;import com.example.smartmall.shared.error.*;import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;import java.util.*;import java.util.concurrent.atomic.AtomicLong;import org.junit.jupiter.api.*;import org.springframework.dao.DataAccessResourceFailureException;
class ProductCleanupTaskServiceTests{
 final ProductCleanupRepository repo=mock(ProductCleanupRepository.class);final ProductRebuildRepository history=mock(ProductRebuildRepository.class);final ProductIndexCleanupSnapshotService snapshots=mock(ProductIndexCleanupSnapshotService.class);final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
 final ProductCleanupTaskService service=new ProductCleanupTaskService(repo,history,snapshots,indexes,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC),new TraceIdGenerator());
 @BeforeEach void setup(){when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));when(snapshots.currentActor()).thenReturn(7L);when(repo.lockNamespace(NS)).thenReturn(true);}
 @Test void exhaustedWindowRequiresHumanReviewBeforeAnotherPermit(){var t=task("DELETING",3);var c=new ProductCleanupClaim(t,"owner","token");when(repo.owned(c,NOW)).thenReturn(Optional.of(t));assertThat(service.permit(c,review(true))).isFalse();verify(repo).review(100,ProductCleanupFailure.DELETE_RETRY_LIMIT.name(),NOW);verify(repo,never()).attempt(anyLong(),any());verify(snapshots,never()).confirmForActor(any());}
 @Test void staleClaimCannotCompleteOrRecordAudit(){var c=new ProductCleanupClaim(task("DELETING",1),"owner","token");assertThat(service.complete(c,ProductIndexRemoval.Result.DELETE_CONFIRMED)).isFalse();verify(repo,never()).complete(anyLong(),any(),any());verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 @Test void anyRegisteredDeleteAttemptPreventsCancellation(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("DELETING",1)));assertThatThrownBy(()->service.cancel(100)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));verify(repo,never()).cancel(anyLong(),any());}
 @Test void cancellationNaturallyReplaysWithoutDuplicateAudit(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("CANCELLED",0)));assertThat(service.cancel(100).status()).isEqualTo("CANCELLED");verify(repo,never()).cancel(anyLong(),any());verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 @Test void changedRequestHashCannotReplayAnotherConfirmedScope(){when(repo.findRequest(7,command().requestId())).thenReturn(Optional.of(task("PENDING",0)));assertThatThrownBy(()->service.replay(command(),"b".repeat(64))).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
 @Test void manualCompletionReplayRequiresSameAuditProof(){var done=completedAbsent();when(repo.find(100,NS)).thenReturn(Optional.of(done));when(repo.reconciliationHash(100)).thenReturn(Optional.of(HASH));assertThat(service.reconciliationReplay(100,HASH)).contains(done);assertThatThrownBy(()->service.reconciliationReplay(100,"b".repeat(64))).isInstanceOf(ApiException.class);verify(repo,never()).complete(anyLong(),any(),any());}
 @Test void reauthorizedTaskCannotBeOverwrittenByOldObservation(){var old=task("REVIEW_REQUIRED",1);when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",1)));assertThatThrownBy(()->service.reconcile(old,new ProductIndexInventory.Observation(false,null,false),HASH)).isInstanceOf(ApiException.class);verify(repo,never()).complete(anyLong(),any(),any());}
 @Test void presentOriginalCannotConcludeEvenWithAnAbsentClaim(){var old=task("REVIEW_REQUIRED",1);when(repo.lock(100,NS)).thenReturn(Optional.of(old));assertThatThrownBy(()->service.reconcile(old,new ProductIndexInventory.Observation(true,"uuid-2",false),HASH)).isInstanceOf(ApiException.class);verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("list", Long.class, int.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isTrue();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(5);
 }
 @Test void invalidHistoryBoundsAreRejectedBeforeAuthorization(){code(()->service.list(null,21),ErrorCode.VALIDATION_FAILED);code(()->service.list(0L,20),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());}
 @Test void currentDatabaseRevocationStopsHistoryBeforeReturn(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());}
 @Test void historyThenCurrentGrantRevocationWithholdsPage(){when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return List.of();});code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);verify(repo).list(NS,null,21);verify(snapshots,times(2)).currentActor();}
 @Test void historyThenIdentityChangeWithholdsPage(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{id.set(8);return List.of();});code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}
 @Test void historyThenAuthorizationDependencyFailureIsUnavailable(){when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return List.of();});code(()->service.list(null,20),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 @Test void absentAuthenticationDuringHistoryRecheckStopsPage(){when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return List.of();});code(()->service.list(null,20),ErrorCode.UNAUTHORIZED);}
 @Test void actorIdentityMismatchDuringHistoryStopsReturn(){when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{when(snapshots.currentActor()).thenReturn(8L);return List.of();});code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}
 @Test void detailUsesShortReadCommittedReadTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("detail", long.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isTrue();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(5);
 }
 @Test void invalidDetailIdIsRejectedBeforeAuthorization(){code(()->service.detail(0),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).find(anyLong(),anyString());}
 @Test void currentDatabaseRevocationStopsDetailBeforeReturn(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.detail(100),ErrorCode.ACCESS_DENIED);verify(repo,never()).find(anyLong(),anyString());}
 @Test void detailThenCurrentGrantRevocationWithholdsTask(){when(repo.find(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return Optional.of(task("PENDING",0));});code(()->service.detail(100),ErrorCode.ACCESS_DENIED);verify(repo).find(100,NS);verify(snapshots,times(2)).currentActor();}
 @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.find(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return Optional.empty();});code(()->service.detail(100),ErrorCode.ACCESS_DENIED);}
 @Test void detailThenIdentityChangeWithholdsTask(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());when(repo.find(100,NS)).thenAnswer(i->{id.set(8);return Optional.of(task("PENDING",0));});code(()->service.detail(100),ErrorCode.ACCESS_DENIED);}
 @Test void detailThenAuthorizationDependencyFailureIsUnavailable(){when(repo.find(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return Optional.of(task("PENDING",0));});code(()->service.detail(100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void absentAuthenticationDuringDetailRecheckStopsTask(){when(repo.find(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return Optional.of(task("PENDING",0));});code(()->service.detail(100),ErrorCode.UNAUTHORIZED);}
 @Test void cancelUsesShortReadCommittedWriteTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("cancel", long.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isFalse();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 @Test void invalidCancelIdIsRejectedBeforeAuthorization(){code(()->service.cancel(0),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).lock(anyLong(),anyString());}
 @Test void currentDatabaseRevocationStopsCancelBeforeWrite(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);verify(repo,never()).lock(anyLong(),anyString());verify(repo,never()).cancel(anyLong(),any());}
 @Test void cancelThenCurrentGrantRevocationWithholdsJob(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);verify(repo).cancel(eq(100L),any());verify(snapshots,times(2)).currentActor();}
 @Test void missingCancelThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.lock(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return Optional.empty();});code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);verify(repo,never()).cancel(anyLong(),any());}
 @Test void cancelThenIdentityChangeWithholdsJob(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));doAnswer(i->{id.set(8);return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);}
 @Test void cancelThenAuthorizationDependencyFailureIsUnavailable(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));doAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.cancel(100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 @Test void absentAuthenticationDuringCancelRecheckStopsJob(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.cancel(100),ErrorCode.UNAUTHORIZED);}
 void admit(){var r=review(true);when(history.lockJob(20,NS)).thenReturn(Optional.of(r.snapshot().jobs().getFirst()));when(repo.findRequest(7,command().requestId())).thenReturn(Optional.empty());when(repo.incarnation(NS,2,"uuid-2")).thenReturn(Optional.empty());when(repo.find(anyLong(),eq(NS))).thenReturn(Optional.of(task("PENDING",0)));}
 @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("create", ProductCleanupCommand.class, String.class, ProductIndexCleanupService.Review.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isFalse();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 @Test void invalidCleanupRequestIsRejectedBeforeAuthorization(){code(()->service.create(null,HASH,review(true)),ErrorCode.VALIDATION_FAILED);code(()->service.create(command(),null,review(true)),ErrorCode.VALIDATION_FAILED);code(()->service.create(command(),HASH,null),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).insert(any(),any(),any());}
 @Test void currentDatabaseRevocationStopsCleanupRequestBeforeWrite(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);verify(repo,never()).insert(any(),any(),any());verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 @Test void cleanupRequestThenCurrentGrantRevocationWithholdsTask(){admit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);verify(repo).insert(any(),any(),any());verify(snapshots,times(2)).currentActor();}
 @Test void existingCleanupRequestThenCurrentGrantRevocationWithholdsReplay(){when(repo.findRequest(7,command().requestId())).thenReturn(Optional.of(task("PENDING",0)));doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return true;}).when(repo).lockNamespace(NS);code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);verify(repo,never()).insert(any(),any(),any());}
 @Test void cleanupRequestThenIdentityChangeWithholdsTask(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());admit();doAnswer(i->{id.set(8);return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);}
 @Test void cleanupRequestThenAuthorizationDependencyFailureIsUnavailable(){admit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.create(command(),HASH,review(true)),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 @Test void absentAuthenticationDuringCleanupRequestRecheckStopsTask(){admit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.create(command(),HASH,review(true)),ErrorCode.UNAUTHORIZED);}
 void resumeAdmit(){var r=review(true);when(history.lockJob(20,NS)).thenReturn(Optional.of(r.snapshot().jobs().getFirst()));when(repo.lock(100,NS)).thenReturn(Optional.of(task("REVIEW_REQUIRED",0)));when(repo.find(100,NS)).thenReturn(Optional.of(task("PENDING",0)));}
 @Test void resumeUsesShortReadCommittedWriteTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("resume", long.class, ProductIndexCleanupService.Review.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isFalse();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 @Test void invalidCleanupResumeIsRejectedBeforeAuthorization(){code(()->service.resume(0,review(true)),ErrorCode.VALIDATION_FAILED);code(()->service.resume(100,null),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 @Test void currentDatabaseRevocationStopsCleanupResumeBeforeWrite(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 @Test void cleanupResumeThenCurrentGrantRevocationWithholdsTask(){resumeAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);verify(repo).resume(eq(100L),eq(7L),anyString(),any());verify(snapshots,times(2)).currentActor();}
 @Test void missingCleanupResumeThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.lock(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return Optional.empty();});code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 @Test void cleanupResumeThenIdentityChangeWithholdsTask(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());resumeAdmit();doAnswer(i->{id.set(8);return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);}
 @Test void cleanupResumeThenAuthorizationDependencyFailureIsUnavailable(){resumeAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.resume(100,review(true)),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 @Test void absentAuthenticationDuringCleanupResumeRecheckStopsTask(){resumeAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.resume(100,review(true)),ErrorCode.UNAUTHORIZED);}
 void reconcileAdmit(){when(repo.lock(100,NS)).thenReturn(Optional.of(task("REVIEW_REQUIRED",1)));when(repo.find(100,NS)).thenReturn(Optional.of(completedAbsent()));}
 ProductIndexInventory.Observation absent(){return new ProductIndexInventory.Observation(false,null,false);}
 @Test void reconcileUsesShortReadCommittedWriteTransaction() throws Exception {
  var transaction = ProductCleanupTaskService.class.getMethod("reconcile", ProductCleanupTask.class, ProductIndexInventory.Observation.class, String.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  assertThat(transaction).isNotNull();
  assertThat(transaction.readOnly()).isFalse();
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 @Test void invalidCleanupReconcileIsRejectedBeforeAuthorization(){code(()->service.reconcile(null,absent(),HASH),ErrorCode.VALIDATION_FAILED);code(()->service.reconcile(task("REVIEW_REQUIRED",1),null,HASH),ErrorCode.VALIDATION_FAILED);code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),null),ErrorCode.VALIDATION_FAILED);verify(snapshots,never()).currentActor();verify(repo,never()).complete(anyLong(),any(),any());}
 @Test void currentDatabaseRevocationStopsCleanupReconcileBeforeWrite(){when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);verify(repo,never()).complete(anyLong(),any(),any());}
 @Test void cleanupReconcileThenCurrentGrantRevocationWithholdsTask(){reconcileAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);verify(repo).complete(eq(100L),eq(ProductIndexRemoval.Result.ABSENT_CONFIRMED),any());verify(snapshots,times(2)).currentActor();}
 @Test void missingCleanupReconcileThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.lock(100,NS)).thenAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));return Optional.empty();});code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);verify(repo,never()).complete(anyLong(),any(),any());}
 @Test void cleanupReconcileThenIdentityChangeWithholdsTask(){var id=new AtomicLong(7);when(snapshots.currentActor()).thenAnswer(i->id.get());reconcileAdmit();doAnswer(i->{id.set(8);return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);}
 @Test void cleanupReconcileThenAuthorizationDependencyFailureIsUnavailable(){reconcileAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 @Test void absentAuthenticationDuringCleanupReconcileRecheckStopsTask(){reconcileAdmit();doAnswer(i->{when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.UNAUTHORIZED);}
 void code(Runnable operation,ErrorCode expected){assertThatThrownBy(operation::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}
 ProductCleanupTask completedAbsent(){var t=task("COMPLETED",1);return new ProductCleanupTask(t.id(),t.taskNo(),t.namespace(),t.sourceJobId(),t.requestedBy(),t.authorizedBy(),t.requestHash(),t.generation(),t.dimensions(),t.indexUuid(),t.previewHash(),t.status(),t.deleteAttempts(),t.retryAttempts(),"ABSENT_CONFIRMED",null,null,null,null,t.createdAt(),t.startedAt(),NOW);}

}
