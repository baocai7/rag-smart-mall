package com.example.smartmall.search;

import static com.example.smartmall.search.ProductRebuildFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

class ProductPublicationExecutorTests {
    final ProductPublicationLeaseService leases=mock(ProductPublicationLeaseService.class);
    final ProductIndexPublication publication=mock(ProductIndexPublication.class);
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final EmbeddingContractDescriptor model=mock(EmbeddingContractDescriptor.class);
    final ScheduledExecutorService heartbeat=Executors.newSingleThreadScheduledExecutor();
    final ProductPublicationClaim claim=new ProductPublicationClaim(status(job(1,3,1,10,12),"PUBLISHING",null),7,"owner","token");
    final ProductPublicationExecutor executor=new ProductPublicationExecutor(leases,publication,catalog,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),model,new ProductRebuildProperties(true,2,1000,0,1000,Duration.ofSeconds(30)),heartbeat,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    @BeforeEach void setup(){when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));when(leases.heartbeat(claim)).thenReturn(true);when(leases.manifestMatches(claim.job())).thenReturn(true);when(leases.permitSwitch(claim)).thenReturn(true);when(leases.activate(claim)).thenReturn(true);when(leases.acknowledgeBatch(claim)).thenReturn(true);when(leases.items(10,0)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));when(leases.items(10,1)).thenReturn(List.of());when(catalog.publicationRequirements(0,20)).thenReturn(List.of(new CatalogProductIndexQueryService.PublicationRequirement(1,2,true)));when(catalog.publicationRequirements(1,20)).thenReturn(List.of());when(publication.covers(eq(claim.job()),anyList())).thenReturn(true);when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.SOURCE,ProductIndexPublication.AliasState.TARGET);when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));}
    @AfterEach void close(){heartbeat.shutdownNow();assertThat(Thread.currentThread().isInterrupted()).isFalse();}
    @Test void validatesManifestAndCurrentCatalogBeforeSwitchThenAcknowledges(){executor.execute(claim);var order=inOrder(publication,leases);order.verify(publication).inspect(claim.job());order.verify(publication).verifyTarget(claim.job());order.verify(publication,times(2)).covers(eq(claim.job()),anyList());order.verify(leases).permitSwitch(claim);order.verify(publication).switchAlias(claim.job());order.verify(publication).inspect(claim.job());order.verify(leases).activate(claim);order.verify(leases).acknowledgeBatch(claim);}
    @Test void alreadySwitchedAliasRecoversWithoutProviderContractOrPermission(){when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.TARGET);executor.execute(claim);verifyNoInteractions(model,catalog);verify(publication,never()).switchAlias(any());verify(leases,never()).permitSwitch(any());verify(leases).activate(claim);verify(leases).acknowledgeBatch(claim);}
    @Test void unexpectedAliasRemainsPublishingWithoutAnySwitch(){when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.CONFLICT);executor.execute(claim);verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);verify(publication,never()).switchAlias(any());verify(leases,never()).activate(any());}
    @Test void missingCurrentDocumentPreventsSwitchEvenWhenManifestCountMatches(){when(publication.covers(eq(claim.job()),anyList())).thenReturn(true,false);executor.execute(claim);verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);verify(publication,never()).switchAlias(any());}
    @Test void revokedPublisherCannotIssueNewAliasChange(){when(leases.permitSwitch(claim)).thenReturn(false);executor.execute(claim);verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_PERMISSION_REVOKED);verify(publication,never()).switchAlias(any());}
    @Test void lostLeaseStopsBeforeRemoteCallsOrFalseTerminalState(){when(leases.heartbeat(claim)).thenReturn(false);executor.execute(claim);verifyNoInteractions(publication);verify(leases,never()).defer(any(),any());}
    @Test void unknownSwitchResultIsDeferredAndDoesNotActivateDatabase(){doThrow(new IllegalStateException("SYNTHETIC_PRIVATE_BODY")).when(publication).switchAlias(claim.job());executor.execute(claim);verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_DEPENDENCY_UNAVAILABLE);verify(leases,never()).activate(any());}
    @Test void changedContractCannotPublishButDeferralFailureIsStillRecoverable(){when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));doThrow(new IllegalStateException("Synthetic unavailable")).when(leases).defer(any(),any());assertThatCode(()->executor.execute(claim)).doesNotThrowAnyException();verify(publication,never()).switchAlias(any());verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_CONTRACT_CHANGED);}
}
