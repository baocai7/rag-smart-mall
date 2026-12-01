// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ 流式断言工具，核对结果和异常。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 模拟、桩设定与交互验证工具。
import static org.mockito.Mockito.*;
// 引入目录应用层服务、命令及视图类型，构造待测调用。
import com.example.smartmall.catalog.application.*;
// 引入目录领域层仓储接口和测试数据模型。
import com.example.smartmall.catalog.domain.*;
// 引入 com.example.smartmall.shared.error 中本组测试使用的类型。
import com.example.smartmall.shared.error.*;
// 引入测试登录身份数据。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入可替换的当前登录身份来源。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入生成索引事件及审计追踪 ID 的组件。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 java.time 中本组测试使用的类型。
import java.time.*;
// 引入 java.util 中本组测试使用的类型。
import java.util.*;
// 引入 org.junit.jupiter.api 中本组测试使用的类型。
import org.junit.jupiter.api.*;
// 引入 Mockito ArgumentCaptor 参数匹配或模拟工具。
import org.mockito.ArgumentCaptor;
// 引入模拟数据库完整性约束失败的异常。
import org.springframework.dao.DataIntegrityViolationException;
// 引入模拟唯一键冲突的异常。
import org.springframework.dao.DuplicateKeyException;

// 验证商品主体创建及更新服务的业务行为、错误边界及返回数据。
class ProductWriteServiceTests {
    // 创建 ProductWriteRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductWriteRepository repository=mock(ProductWriteRepository.class);
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductAdministrationRepository reads=mock(ProductAdministrationRepository.class);
    // 创建 ProductStatusRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductStatusRepository events=mock(ProductStatusRepository.class);
    // 创建 ProductIdGenerator 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductIdGenerator ids=mock(ProductIdGenerator.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 创建 JSON 映射器，解析事件载荷或构造受控规格数据。
    final ObjectMapper mapper=new ObjectMapper();
    // 为服务提供事件追踪 ID 生成器，配合固定时钟得到可验证的事件时间。
    final ProductWriteService service=new ProductWriteService(repository,reads,ids,mapper,events,new TraceIdGenerator(),Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"),ZoneOffset.UTC),principals);
    // 构造 UpdateProductCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final UpdateProductCommand command=new UpdateProductCommand(null,false,null,"New title",false,null,false,null,false,null,false,null,4,7);
    // 创建指定商品状态与版本的仓储记录，让更新和事件用例切换当前数据库事实。
    ProductWriteRepository.ProductRecord row(String status,long version){return new ProductWriteRepository.ProductRecord(1,"P-1",2,null,"Old title",null,"[]",null,null,status,version);}
    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    @BeforeEach void setup(){
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",4)));
        // 将“按预期版本更新目录记录”的判断结果设为 true。
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(true);
        // 为“读取商品聚合详情”指定本场景需要的返回数据。
        when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        // 为“读取商品聚合详情”指定本场景需要的返回数据。
        when(reads.findDetail(99)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        // 为“生成新记录 ID”指定本场景需要的返回数据。
        when(ids.nextId()).thenReturn(99L);
        // 将“检查引用分类是否存在”的判断结果设为 true。
        when(repository.categoryExists(12)).thenReturn(true);
    }
    // 通过反射验证创建方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = ProductWriteService.class.getMethod("create", CreateProductCommand.class)
                // 从反射得到的方法上读取事务注解，供后续核对事务配置。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 确认待测方法确实声明了事务注解。
        assertThat(transaction).isNotNull();
        // 核对事务的只读标记为 false，确保写入方法可修改数据库。
        assertThat(transaction.readOnly()).isFalse();
        // 核对事务的传播方式符合本用例要求。
        assertThat(transaction.propagation())
                // 确认每次调用开启独立新事务。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 核对事务的隔离级别符合本用例要求。
        assertThat(transaction.isolation())
                // 确认读取已提交数据，避免长事务快照影响当前授权复核。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 核对事务的超时秒数符合本用例要求。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 通过反射验证更新方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void updateUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = ProductWriteService.class.getMethod("update", long.class, UpdateProductCommand.class)
                // 从反射得到的方法上读取事务注解，供后续核对事务配置。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 确认待测方法确实声明了事务注解。
        assertThat(transaction).isNotNull();
        // 核对事务的只读标记为 false，确保写入方法可修改数据库。
        assertThat(transaction.readOnly()).isFalse();
        // 核对事务的传播方式符合本用例要求。
        assertThat(transaction.propagation())
                // 确认每次调用开启独立新事务。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 核对事务的隔离级别符合本用例要求。
        assertThat(transaction.isolation())
                // 确认读取已提交数据，避免长事务快照影响当前授权复核。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 核对事务的超时秒数符合本用例要求。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 验证在售商品更新保留空品牌，并在数据库更新后追加携带新版本的索引更新事件。
    @Test void liveEditPreservesNullableBrandAndAppendsCurrentVersionEvent()throws Exception{
        // 捕获写入 Outbox 的事件实参，继续核对聚合版本和 JSON 载荷。
        service.update(1,command);var event=ArgumentCaptor.forClass(ProductStatusRepository.ProductOutboxEvent.class);var order=inOrder(repository,events);order.verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);order.verify(events).appendOutbox(event.capture());
        // 断言事件聚合版本等于预期值。
        assertThat(event.getValue().aggregateVersion()).isEqualTo(5);assertThat(event.getValue().eventType()).isEqualTo("PRODUCT_UPSERT");var body=mapper.readTree(event.getValue().payloadJson());assertThat(body.path("productId").asText()).isEqualTo("1");assertThat(body.path("targetVersion").asLong()).isEqualTo(5);assertThat(body.path("status").asText()).isEqualTo("ON_SALE");
    }
    // 遍历草稿和下架商品，验证普通编辑不会生成在售商品的索引更新事件。
    @Test void draftsAndOffSaleEditsDoNotInventLiveProjectionWork(){for(String status:List.of("DRAFT","OFF_SALE")){when(repository.findForUpdate(1)).thenReturn(Optional.of(row(status,4)));service.update(1,command);}verifyNoInteractions(events);}
    // 验证请求版本落后时既不修改商品，也不追加索引事件。
    @Test void staleVersionDoesNotUpdateOrEmit(){when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",5)));assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));verify(repository,never()).update(anyLong(),anyLong(),any(),anyString(),any(),any(),any(),any(),anyLong(),anyLong());verifyNoInteractions(events);}
    // 验证乐观锁更新返回失败时不得继续排队索引事件。
    @Test void rejectedOptimisticWriteCannotQueueAnEvent(){when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(false);assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class);verifyNoInteractions(events);}
    // 验证 Outbox 持久化失败被转换为不泄露内部 SQL 的依赖不可用异常，以触发事务回滚。
    @Test void outboxFailureBecomesSanitizedUnavailableForTransactionalRollback(){doThrow(new DataIntegrityViolationException("SYNTHETIC_PRIVATE_SQL")).when(events).appendOutbox(any());assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).hasMessageNotContaining("SYNTHETIC_PRIVATE_SQL").satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));verify(reads,never()).findDetail(anyLong());}
    // 验证invalid Product No非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidProductNoIsRejectedBeforeAuthorization(){invalid("???", "Title");}
    // 验证invalid Title非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidTitleIsRejectedBeforeAuthorization(){invalid("WRITE_OK", "");}
    // 验证商品纯文本描述中含 HTML 标签时，在授权和数据库写入前返回参数错误。
    @Test void htmlDescriptionIsRejectedBeforeAuthorization(){
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),"<script>",null,7)))
                // 核对异常业务错误码为“参数校验失败”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 验证创建写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void createThenCurrentGrantRevocationRollsBackInsert() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        doAnswer(i -> { after.set(true); return null; }).when(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    // 验证查询发现分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.categoryExists(12)).thenAnswer(i -> { after.set(true); return false; });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void actorMismatchIsDeniedBeforeInsert() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),null,null,8)))
                // 核对异常业务错误码为“访问拒绝”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void authorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
    }
    // 验证invalid Update Title非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidUpdateTitleIsRejectedBeforeAuthorization() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,"",false,null,false,null,false,null,false,null,4,7)))
                // 核对异常业务错误码为“参数校验失败”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }
    // 验证更新描述含 HTML 标签时，在授权与锁定商品前返回参数错误。
    @Test void htmlUpdateDescriptionIsRejectedBeforeAuthorization() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,null,false,null,false,null,true,"<script>",false,null,4,7)))
                // 核对异常业务错误码为“参数校验失败”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }
    // 验证更新写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void updateThenCurrentGrantRevocationRollsBackWrite() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenAnswer(i -> { after.set(true); return true; });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    // 验证查询发现更新目标不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingUpdateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).update(anyLong(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong(), anyLong());
    }
    // 验证查询发现更新时引用的分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingUpdateCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.categoryExists(99)).thenAnswer(i -> { after.set(true); return false; });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(99L,false,null,null,false,null,false,null,false,null,false,null,4,7)))
                // 核对异常业务错误码为“访问拒绝”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).update(anyLong(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong(), anyLong());
    }
    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void updateActorMismatchIsDeniedBeforeLookup() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,null,false,null,false,null,false,null,false,null,4,8)))
                // 核对异常业务错误码为“访问拒绝”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }
    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void updateAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }
    // 验证查询发现详情不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void createMissingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        doAnswer(i -> { after.set(true); return null; }).when(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        // 模拟“读取商品聚合详情”没有查到结果。
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    // 验证当前身份仍有数据库授权时，缺失的资源或管理详情返回资源不存在。
    @Test void createMissingDetailWhenStillAuthorizedIsNotFound() {
        // 模拟“读取商品聚合详情”没有查到结果。
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“资源不存在”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    // 验证查询发现详情不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void updateMissingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenAnswer(i -> { after.set(true); return true; });
        // 模拟“读取商品聚合详情”没有查到结果。
        when(reads.findDetail(1)).thenReturn(Optional.empty());
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    // 验证当前身份仍有数据库授权时，缺失的资源或管理详情返回资源不存在。
    @Test void updateMissingDetailWhenStillAuthorizedIsNotFound() {
        // 模拟“读取商品聚合详情”没有查到结果。
        when(reads.findDetail(1)).thenReturn(Optional.empty());
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“资源不存在”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    // 模拟详情回读的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void createFindDetailFailureIsSanitized() {
        // 模拟“读取商品聚合详情”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.findDetail(99)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    // 模拟详情回读的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void updateFindDetailFailureIsSanitized() {
        // 模拟“读取商品聚合详情”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.findDetail(1)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    // 验证创建后的详情缺失发生在插入之后，并且服务确实尝试回读新商品。
    @Test void createMissingDetailDoesNotSkipInsert() {
        // 模拟“读取商品聚合详情”没有查到结果。
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        // 确认确实执行了“读取商品聚合详情”，并核对传入参数。
        verify(reads).findDetail(99);
    }
    // 验证检测到商品编号重复后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void duplicateProductNoThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.existsProductNo("WRITE_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 验证当前身份仍有数据库授权时，重复编号或唯一键冲突返回状态冲突。
    @Test void duplicateProductNoWhenStillAuthorizedIsConflict() {
        // 将“检查商品编号是否重复”的判断结果设为 true。
        when(repository.existsProductNo("WRITE_OK", 99L)).thenReturn(true);
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“状态或版本冲突”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 验证检测到唯一键重复后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void duplicateKeyThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        doAnswer(i -> { after.set(true); throw new DuplicateKeyException("dup"); }).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    // 验证当前身份仍有数据库授权时，重复编号或唯一键冲突返回状态冲突。
    @Test void duplicateKeyWhenStillAuthorizedIsConflict() {
        // 模拟仓储写入抛出约束异常，验证唯一键冲突或索引事件失败的处理。
        doThrow(new DuplicateKeyException("dup")).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“状态或版本冲突”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    // 模拟商品编号查重的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void existsProductNoFailureIsSanitized() {
        // 设置“检查商品编号是否重复”的模拟调用，后续给出返回值或回调。
        when(repository.existsProductNo("WRITE_OK", 99L))
                // 构造 DataAccessResourceFailureException，作为本场景的确定输入或依赖。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    // 验证商品编号重复时直接返回冲突，不回读商品详情。
    @Test void duplicateProductNoDoesNotReadDetail() {
        // 将“检查商品编号是否重复”的判断结果设为 true。
        when(repository.existsProductNo("WRITE_OK", 99L)).thenReturn(true);
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        // 确认没有执行“读取商品聚合详情”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).findDetail(anyLong());
    }
    // 验证插入触发唯一键冲突后不会继续读取新商品详情。
    @Test void duplicateKeyDoesNotReadDetail() {
        // 模拟仓储写入抛出约束异常，验证唯一键冲突或索引事件失败的处理。
        doThrow(new DuplicateKeyException("dup")).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        // 确认没有执行“读取商品聚合详情”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).findDetail(anyLong());
    }
    // 构造 CreateProductCommand 输入，固定本场景的业务字段、预期版本及操作人。
    private CreateProductCommand create(){return new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),null,null,7);}
    // 构造无效输入并确认在读取身份、授权或写入数据库前即返回参数错误。
    private void invalid(String productNo, String title) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(new CreateProductCommand(productNo,12L,null,title,null,List.of(),null,null,7)))
                // 核对异常业务错误码为“参数校验失败”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
}
