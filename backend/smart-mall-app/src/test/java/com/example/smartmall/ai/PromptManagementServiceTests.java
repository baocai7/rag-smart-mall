package com.example.smartmall.ai;

// 引入 assertThat，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 *，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.ArgumentMatchers.*;
// 引入 *，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.mockito.Mockito.*;

// 引入 PromptManagementService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.application.PromptManagementService;
// 引入 *，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.*;
// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 ObjectMapper，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Clock，提供时间、集合、数值或传输等基础类型。
import java.time.Clock;
// 引入 Instant，提供时间、集合、数值或传输等基础类型。
import java.time.Instant;
// 引入 ZoneOffset，提供时间、集合、数值或传输等基础类型。
import java.time.ZoneOffset;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;
// 引入 Set，提供时间、集合、数值或传输等基础类型。
import java.util.Set;
// 引入 AtomicBoolean，提供时间、集合、数值或传输等基础类型。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong，提供时间、集合、数值或传输等基础类型。
import java.util.concurrent.atomic.AtomicLong;
// 引入 BeforeEach，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.dao.DataAccessResourceFailureException;

// 以仓储和当前身份替身验证提示词管理服务的输入规范化、实时授权、身份稳定性和写入参数。
class PromptManagementServiceTests {
    // 模拟模型与提示词仓储，控制查询及写入结果和实时数据库授权。
    private final PromptManagementRepository repository = mock(PromptManagementRepository.class);
    // 模拟当前登录身份，可在一次操作的前后切换账号或变为未认证。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 合成平台管理员身份，专门用于第四版草稿创建的参数核对。
    private final CurrentPrincipal admin = new CurrentPrincipal(99L, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"));
    // 创建被测服务；使用固定 UTC 时钟和真实 JSON 编解码器，所有数据库操作由替身接管。
    private final PromptManagementService service = new PromptManagementService(repository,
            new ObjectMapper(), Clock.fixed(Instant.parse("2026-10-20T00:00:00Z"), ZoneOffset.UTC),
            new TraceIdGenerator(), principals);

    // 每个用例执行前重建默认认证与查询行为，避免测试之间共享授权状态。
    @BeforeEach
    // 每个用例从用户 7 已认证且数据库授权有效开始，查询默认返回空列表；用例可单独改变身份或权限。
    void setUp() {
        // 默认当前用户为 7；其角色集合可为空，因为服务还会读取仓储的实时权限。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true);
        // 安排模型查询的结果或回调；此用例据此模拟正常读取与读取期间的身份/授权变化。
        when(repository.findModelProfiles(nullable(String.class), nullable(String.class))).thenReturn(List.of());
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(nullable(String.class))).thenReturn(List.of());
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions(anyString(), nullable(String.class))).thenReturn(List.of());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 验证模型能力和状态先去空白并转为大写；null 过滤项原样表示不过滤。
    void normalizesModelFiltersBeforeQuery() {
        // 执行模型列表读取，随后验证传给仓储的过滤项是否已规范化。
        service.models(" chat ", " active ");
        // 核对模型查询实际收到的能力及状态过滤参数，或确认失败前确实完成了读取。
        verify(repository).findModelProfiles("CHAT", "ACTIVE");
        // 执行模型列表读取，随后验证传给仓储的过滤项是否已规范化。
        service.models(null, null);
        // 核对模型查询实际收到的能力及状态过滤参数，或确认失败前确实完成了读取。
        verify(repository).findModelProfiles(null, null);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 验证未知模型能力或状态在任何权限查询与模型查询前被拒绝。
    void rejectsMalformedModelFiltersBeforeQuery() {
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.models("IMAGE", null));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.models(null, "RETIRED"));
        // 确认失败在读取模型配置之前发生，禁止已拒绝身份触及结果查询。
        verify(repository, never()).findModelProfiles(nullable(String.class), nullable(String.class));
        // 确认参数错误在当前数据库授权查询之前已被识别，避免无效输入触发依赖调用。
        verify(repository, never()).mayManage(anyLong());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 没有当前认证身份时禁止读取模型配置档案。
    void absentAuthenticationStopsModelsBeforeQuery() {
        // 模拟请求上下文不再提供认证身份，要求服务在查询或写入前停止。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行当前读取或写入动作，并精确断言未认证错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.models(null, null), ErrorCode.UNAUTHORIZED);
        // 确认失败在读取模型配置之前发生，禁止已拒绝身份触及结果查询。
        verify(repository, never()).findModelProfiles(any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 数据库实时管理权限已撤销时，在读取模型档案前拒绝。
    void currentDatabaseRevocationStopsModelsBeforeQuery() {
        // 模拟数据库当前权限已撤销，不能仅依赖认证信息继续操作。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
        // 确认失败在读取模型配置之前发生，禁止已拒绝身份触及结果查询。
        verify(repository, never()).findModelProfiles(any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 查询过程中撤销管理权限时，返回前的再次授权检查必须阻止档案泄露。
    void modelsReadThenCurrentGrantRevocationWithholdsProfiles() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排模型查询的结果或回调；此用例据此模拟正常读取与读取期间的身份/授权变化。
        when(repository.findModelProfiles(isNull(), isNull())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟已经读取出模型档案；服务应先复核授权再决定能否返回给调用方。
            return List.of(profile());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 查询过程中切换为另一账号时，即使新账号也有权限，仍不得返回前一账号操作的结果。
    void modelsReadThenIdentityChangeWithholdsProfiles() {
        // 保存当前认证用户 ID，后续仓储回调可将其切换为另一用户。
        var id = new AtomicLong(7);
        // 每次重新读取当前用户 ID，允许用例在仓储操作中切换身份来检验末次复核。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 即使两次身份都具备权限，服务仍必须单独校验是否换号。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 安排模型查询的结果或回调；此用例据此模拟正常读取与读取期间的身份/授权变化。
        when(repository.findModelProfiles(isNull(), isNull())).thenAnswer(i -> {
            // 在模拟仓储操作期间把当前用户从 7 改为 8，验证跨身份结果被阻止。
            id.set(8);
            // 模拟已经读取出模型档案；服务应先复核授权再决定能否返回给调用方。
            return List.of(profile());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 读后授权复核的数据库依赖故障应返回依赖不可用，而不是泄露已经读取的模型档案。
    void modelsReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true)
                // 模拟末次数据库授权检查失败，内部连接池细节不能进入对外错误。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 安排模型查询的结果或回调；此用例据此模拟正常读取与读取期间的身份/授权变化。
        when(repository.findModelProfiles(isNull(), isNull())).thenReturn(List.of(profile()));
        // 执行当前读取或写入动作，并精确断言依赖暂时不可用错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.models(null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对模型查询实际收到的能力及状态过滤参数，或确认失败前确实完成了读取。
        verify(repository).findModelProfiles(isNull(), isNull());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 验证模板状态先规范化为 ENABLED，null 则不筛选状态。
    void normalizesTemplateFiltersBeforeQuery() {
        // 执行模板列表读取，随后核对启用状态与空过滤语义。
        service.templates(" enabled ");
        // 核对模板状态过滤的实际仓储参数，区分已规范化与空过滤。
        verify(repository).findTemplates("ENABLED");
        // 执行模板列表读取，随后核对启用状态与空过滤语义。
        service.templates(null);
        // 核对模板状态过滤的实际仓储参数，区分已规范化与空过滤。
        verify(repository).findTemplates(null);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 模板状态只允许启用或禁用，版本状态与模型状态不能混作模板状态。
    void rejectsMalformedTemplateFiltersBeforeQuery() {
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.templates("RETIRED"));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.templates("ACTIVE"));
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
        // 确认参数错误在当前数据库授权查询之前已被识别，避免无效输入触发依赖调用。
        verify(repository, never()).mayManage(anyLong());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 未认证时不读取提示词模板概览。
    void absentAuthenticationStopsTemplatesBeforeQuery() {
        // 模拟请求上下文不再提供认证身份，要求服务在查询或写入前停止。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行当前读取或写入动作，并精确断言未认证错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.templates(null), ErrorCode.UNAUTHORIZED);
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 管理授权已撤销时不调用模板查询。
    void currentDatabaseRevocationStopsTemplatesBeforeQuery() {
        // 模拟数据库当前权限已撤销，不能仅依赖认证信息继续操作。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 读取模板时发生撤权，末次复核必须拒绝返回已读模板。
    void templatesReadThenCurrentGrantRevocationWithholdsTemplates() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟已经读取出模板；返回前仍需完成实时授权检查。
            return List.of(template());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 读取模板时当前用户改变，末次身份比较应拒绝返回结果。
    void templatesReadThenIdentityChangeWithholdsTemplates() {
        // 保存当前认证用户 ID，后续仓储回调可将其切换为另一用户。
        var id = new AtomicLong(7);
        // 每次重新读取当前用户 ID，允许用例在仓储操作中切换身份来检验末次复核。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 即使两次身份都具备权限，服务仍必须单独校验是否换号。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            // 在模拟仓储操作期间把当前用户从 7 改为 8，验证跨身份结果被阻止。
            id.set(8);
            // 模拟已经读取出模板；返回前仍需完成实时授权检查。
            return List.of(template());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 模板已读但复核授权的数据库失败时，统一报告依赖不可用。
    void templatesReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true)
                // 模拟末次数据库授权检查失败，内部连接池细节不能进入对外错误。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        // 执行当前读取或写入动作，并精确断言依赖暂时不可用错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.templates(null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对模板状态过滤的实际仓储参数，区分已规范化与空过滤。
        verify(repository).findTemplates(isNull());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 模板代码和版本状态去空白并统一大写，null 状态仍表示不过滤。
    void normalizesVersionFiltersBeforeQuery() {
        // 执行提示词版本读取，随后核对模板代码和版本状态规范化。
        service.versions(" shopping_rag ", " active ");
        // 核对版本查询收到规范模板代码及正确状态过滤值。
        verify(repository).findVersions("SHOPPING_RAG", "ACTIVE");
        // 执行提示词版本读取，随后核对模板代码和版本状态规范化。
        service.versions("SHOPPING_RAG", null);
        // 核对版本查询收到规范模板代码及正确状态过滤值。
        verify(repository).findVersions("SHOPPING_RAG", null);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 空或超长模板代码、不属于版本枚举的状态都应在查询与授权前拒绝。
    void rejectsMalformedVersionFiltersBeforeQuery() {
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.versions(" ", null));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.versions("x".repeat(65), null));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.versions("SHOPPING_RAG", "ENABLED"));
        // 确认非法输入或未授权身份没有继续读取提示词版本正文。
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
        // 确认参数错误在当前数据库授权查询之前已被识别，避免无效输入触发依赖调用。
        verify(repository, never()).mayManage(anyLong());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 未认证时不读取提示词版本正文。
    void absentAuthenticationStopsVersionsBeforeQuery() {
        // 模拟请求上下文不再提供认证身份，要求服务在查询或写入前停止。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行当前读取或写入动作，并精确断言未认证错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.UNAUTHORIZED);
        // 确认非法输入或未授权身份没有继续读取提示词版本正文。
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 当前数据库授权已撤销时不读取版本列表。
    void currentDatabaseRevocationStopsVersionsBeforeQuery() {
        // 模拟数据库当前权限已撤销，不能仅依赖认证信息继续操作。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
        // 确认非法输入或未授权身份没有继续读取提示词版本正文。
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 读取版本过程中撤权，服务必须在返回前拒绝暴露版本正文。
    void versionsReadThenCurrentGrantRevocationWithholdsVersions() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟已经读取出版本正文，检验后续复核能否阻止泄露。
            return List.of(version());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 读取版本过程中换号时，不能把原操作结果返回给后来的身份。
    void versionsReadThenIdentityChangeWithholdsVersions() {
        // 保存当前认证用户 ID，后续仓储回调可将其切换为另一用户。
        var id = new AtomicLong(7);
        // 每次重新读取当前用户 ID，允许用例在仓储操作中切换身份来检验末次复核。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 即使两次身份都具备权限，服务仍必须单独校验是否换号。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenAnswer(i -> {
            // 在模拟仓储操作期间把当前用户从 7 改为 8，验证跨身份结果被阻止。
            id.set(8);
            // 模拟已经读取出版本正文，检验后续复核能否阻止泄露。
            return List.of(version());
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 版本读取后复核授权发生依赖错误时，返回 DEPENDENCY_UNAVAILABLE。
    void versionsReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true)
                // 模拟末次数据库授权检查失败，内部连接池细节不能进入对外错误。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenReturn(List.of(version()));
        // 执行当前读取或写入动作，并精确断言依赖暂时不可用错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对版本查询收到规范模板代码及正确状态过滤值。
        verify(repository).findVersions(eq("SHOPPING_RAG"), isNull());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 以已有第三版为基础创建第四版草稿，校验正文、变量模式、操作者及审计参数传入仓储；这里只匹配摘要为字符串，未独立比对摘要内容。
    void createsNextImmutableDraftWithSha256() {
        // 切换到显式管理员 99，与创建草稿时传入操作者保持一致。
        when(principals.current()).thenReturn(Optional.of(admin));
        // 允许本场景的管理员 99 执行配置管理。
        when(repository.mayManage(99)).thenReturn(true);
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(null)).thenReturn(List.of(
                new PromptTemplateSummary(7L, "SHOPPING_RAG", "Shopping", "purpose", "ENABLED", 1, 1L)));
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of(
                new PromptVersion(8L, 7L, "SHOPPING_RAG", 3, "old", "hash", "{}", "ACTIVE", 1L,
                        1L, null, null)));
        // 构造第四版草稿的预期返回对象，标记创建人为管理员 99。
        PromptVersion created = new PromptVersion(9L, 7L, "SHOPPING_RAG", 4, "new", "x", "{}",
                "DRAFT", 99L, null, null, null);
        // 仅匹配正确模板、版本号、正文、变量 JSON 和操作者的草稿写入，再执行此场景设定的回调。
        when(repository.createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"))).thenReturn(created);

        // 用小写模板代码和空变量对象发起草稿创建，观察规范化与下一版本参数。
        PromptVersion result = service.createDraft("shopping_rag", "new",
                new ObjectMapper().createObjectNode(), admin);

        // 返回值应当是仓储创建的同一个草稿对象，说明授权复核后未丢失该结果。
        assertThat(result).isSameAs(created);
        // 核对写入使用预期版本、正文和身份；本断言对摘要仅要求字符串，不直接验证 SHA-256 内容。
        verify(repository).createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"));
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 空模板代码或空正文必须在查模板和写草稿前被拒绝。
    void rejectsMalformedDraftFieldsBeforeWrite() {
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.createDraft(" ", "body", new ObjectMapper().createObjectNode(), actor()));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.createDraft("SHOPPING_RAG", " ", new ObjectMapper().createObjectNode(), actor()));
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
        // 确认拒绝路径没有调用草稿写入，避免产生未授权版本。
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 当前认证缺失时，不查询模板且不创建草稿。
    void absentAuthenticationStopsDraftBeforeWrite() {
        // 模拟请求上下文不再提供认证身份，要求服务在查询或写入前停止。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行当前读取或写入动作，并精确断言未认证错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.UNAUTHORIZED);
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
        // 确认拒绝路径没有调用草稿写入，避免产生未授权版本。
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 数据库管理授权撤销后，不进入模板查询或草稿写入。
    void currentDatabaseRevocationStopsDraftBeforeWrite() {
        // 模拟数据库当前权限已撤销，不能仅依赖认证信息继续操作。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
        // 确认失败路径没有继续读取模板列表。
        verify(repository, never()).findTemplates(nullable(String.class));
        // 确认拒绝路径没有调用草稿写入，避免产生未授权版本。
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 写入草稿后发生撤权，末次复核必须抛访问拒绝；本测试使用 mock，不单独验证真实数据库回滚。
    void draftWriteThenCurrentGrantRevocationWithholdsDraft() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        // 仅匹配正确模板、版本号、正文、变量 JSON 和操作者的草稿写入，再执行此场景设定的回调。
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟仓储已完成写入并返回版本对象，服务仍需在方法返回前复核身份和权限。
            return version();
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
        // 核对写入使用预期版本、正文和身份；本断言对摘要仅要求字符串，不直接验证 SHA-256 内容。
        verify(repository).createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 仓储创建草稿过程中换号，服务必须拒绝返回该结果；真实事务回滚由集成验证覆盖。
    void draftWriteThenIdentityChangeWithholdsDraft() {
        // 保存当前认证用户 ID，后续仓储回调可将其切换为另一用户。
        var id = new AtomicLong(7);
        // 每次重新读取当前用户 ID，允许用例在仓储操作中切换身份来检验末次复核。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 即使两次身份都具备权限，服务仍必须单独校验是否换号。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        // 仅匹配正确模板、版本号、正文、变量 JSON 和操作者的草稿写入，再执行此场景设定的回调。
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenAnswer(i -> {
            // 在模拟仓储操作期间把当前用户从 7 改为 8，验证跨身份结果被阻止。
            id.set(8);
            // 模拟仓储已完成写入并返回版本对象，服务仍需在方法返回前复核身份和权限。
            return version();
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 模板不存在但查询过程中撤权时，优先返回拒绝访问，避免通过不存在错误暴露资源信息。
    void missingTemplateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟目标不存在或没有查询结果；服务仍不能跳过返回前的权限复核。
            return List.of();
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("MISSING"), ErrorCode.ACCESS_DENIED);
        // 确认拒绝路径没有调用草稿写入，避免产生未授权版本。
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 零或非数字版本 ID 必须在任何激活写入前被拒绝。
    void rejectsMalformedActivateIdBeforeWrite() {
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.activate("0", actor()));
        // 此输入应在业务处理前被拒绝，并由共用断言确认 VALIDATION_FAILED；调用参数展示本场景的空值、长度或枚举边界。
        assertValidation(() -> service.activate("not-id", actor()));
        // 确认无效 ID、缺失身份或撤权在激活写入之前被拦截。
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 没有当前认证身份时不能激活版本。
    void absentAuthenticationStopsActivateBeforeWrite() {
        // 模拟请求上下文不再提供认证身份，要求服务在查询或写入前停止。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行当前读取或写入动作，并精确断言未认证错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("8", actor()), ErrorCode.UNAUTHORIZED);
        // 确认无效 ID、缺失身份或撤权在激活写入之前被拦截。
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 当前管理权限被撤销时不得调用仓储激活。
    void currentDatabaseRevocationStopsActivateBeforeWrite() {
        // 模拟数据库当前权限已撤销，不能仅依赖认证信息继续操作。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
        // 确认无效 ID、缺失身份或撤权在激活写入之前被拦截。
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 激活写入后撤权，末次授权复核仍必须拒绝返回成功。
    void activateWriteThenCurrentGrantRevocationWithholdsActivation() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排目标版本的激活结果或不存在错误，同时可模拟激活过程中的撤权或换号。
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 模拟仓储已完成写入并返回版本对象，服务仍需在方法返回前复核身份和权限。
            return version();
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
        // 确认此场景确实进入过目标版本写入，拒绝来自操作后的授权复核。
        verify(repository).activate(eq(8L), eq(7L), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 激活过程中当前身份切换时，末次复核必须拒绝结果。
    void activateWriteThenIdentityChangeWithholdsActivation() {
        // 保存当前认证用户 ID，后续仓储回调可将其切换为另一用户。
        var id = new AtomicLong(7);
        // 每次重新读取当前用户 ID，允许用例在仓储操作中切换身份来检验末次复核。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 即使两次身份都具备权限，服务仍必须单独校验是否换号。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 安排目标版本的激活结果或不存在错误，同时可模拟激活过程中的撤权或换号。
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            // 在模拟仓储操作期间把当前用户从 7 改为 8，验证跨身份结果被阻止。
            id.set(8);
            // 模拟仓储已完成写入并返回版本对象，服务仍需在方法返回前复核身份和权限。
            return version();
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 仓储报告版本不存在但同期撤权时，访问拒绝应覆盖资源不存在，避免存在性泄露。
    void missingVersionThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 跨两次授权检查共享撤权时机标志，初始为尚未撤权。
        var after = new AtomicBoolean();
        // 让授权结果随 after 改变，模拟同一操作中途撤权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 安排目标版本的激活结果或不存在错误，同时可模拟激活过程中的撤权或换号。
        when(repository.activate(eq(9L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            // 在模拟查询或写入期间撤销授权，使随后 recheck 必须拒绝返回。
            after.set(true);
            // 仓储模拟版本不存在；同期撤权时服务必须优先暴露访问拒绝而非存在性。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Prompt version was not found.");
        });
        // 执行当前读取或写入动作，并精确断言拒绝访问错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("9", actor()), ErrorCode.ACCESS_DENIED);
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 激活写入完成后授权复核依赖失败时，返回统一依赖不可用错误。
    void activateWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true)
                // 模拟末次数据库授权检查失败，内部连接池细节不能进入对外错误。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 安排目标版本的激活结果或不存在错误，同时可模拟激活过程中的撤权或换号。
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenReturn(version());
        // 执行当前读取或写入动作，并精确断言依赖暂时不可用错误，防止错误分类掩盖授权边界。
        assertCode(() -> service.activate("8", actor()), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认此场景确实进入过目标版本写入，拒绝来自操作后的授权复核。
        verify(repository).activate(eq(8L), eq(7L), any(), any(), any());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 草稿写入后授权复核依赖失败时，不把写入对象当成成功结果返回。
    void draftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 初次数据库授权放行；若下一行配置 thenThrow，代表返回前的复核依赖故障。
        when(repository.mayManage(7)).thenReturn(true)
                // 模拟末次数据库授权检查失败，内部连接池细节不能进入对外错误。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 安排模板列表返回值或回调，供模板存在性、草稿目标定位与权限竞争测试使用。
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        // 安排指定模板已有版本，用于版本查询或计算下一草稿序号。
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        // 仅匹配正确模板、版本号、正文、变量 JSON 和操作者的草稿写入，再执行此场景设定的回调。
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenReturn(version());
        // 执行当前读取或写入动作，并精确断言依赖暂时不可用错误，防止错误分类掩盖授权边界。
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对写入使用预期版本、正文和身份；本断言对摘要仅要求字符串，不直接验证 SHA-256 内容。
        verify(repository).createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString());
    }

    // 声明当前独立的输入或授权竞争场景。
    @Test
    // 变量模式必须为 JSON 对象，数组应在接触仓储之前就被拒绝。
    void rejectsArrayVariablesSchema() {
        // 尝试以数组充当变量模式，必须得到输入校验异常且不访问仓储。
        assertThatThrownBy(() -> service.createDraft("SHOPPING_RAG", "body",
                new ObjectMapper().createArrayNode(), admin))
                // 错误必须以统一 ApiException 表达，避免底层依赖异常越过业务边界。
                .isInstanceOf(ApiException.class)
                // 校验错误应明确指出变量模式字段，便于调用方修复输入。
                .hasMessageContaining("variablesSchema");
        // 变量模式结构错误必须在任何仓储访问之前失败。
        verifyNoInteractions(repository);
    }

    // 创建最小合成聊天模型档案，包含配置键名而无真实认证信息。
    private ModelProfile profile() {
        // 生成合成模型配置档案，模型能力为 CHAT，状态为 ACTIVE。
        return new ModelProfile(1L, "EXTERNAL_CHAT_DEFAULT", "EXTERNAL_API", "CHAT",
                "configured-chat-model", "model.chat.base_url", null, null, "{}", "ACTIVE", 1);
    }

    // 创建已启用且当前生效版本为一的合成购物 RAG 模板。
    private PromptTemplateSummary template() {
        // 生成合成 SHOPPING_RAG 模板概览，已启用并有第一版生效。
        return new PromptTemplateSummary(1L, "SHOPPING_RAG", "Shopping RAG answer",
                "purpose", "ENABLED", 1, 1L);
    }

    // 创建已生效提示词版本的合成返回值，供授权复核场景复用。
    private PromptVersion version() {
        // 生成可用于查询或写入返回的合成第一版提示词对象。
        return new PromptVersion(1L, 1L, "SHOPPING_RAG", 1, "body", "hash", "{}", "ACTIVE",
                1L, 1L, null, null);
    }

    // 构造显式传入服务的用户 7；真实管理授权仍由当前身份与仓储复核决定。
    private CurrentPrincipal actor() {
        // 返回用户 7 的显式操作者对象，配合默认当前身份完成一致性校验。
        return new CurrentPrincipal(7, Set.of(), Set.of());
    }

    // 用有效正文和空变量对象调用草稿创建，便于失败场景只改变目标模板。
    private PromptVersion draft(String code) {
        // 复用有效正文和变量模式创建路径，让测试只需指定目标模板代码。
        return service.createDraft(code, "new", new ObjectMapper().createObjectNode(), actor());
    }

    // 运行传入动作，要求抛 ApiException 且业务错误码等于 code。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行调用方传入动作并捕获异常，供下一行核对业务错误类型和错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 不仅检查异常存在，还精确比较当前场景预期的业务错误码。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    // 运行传入动作，要求得到 ApiException 和 VALIDATION_FAILED 错误码。
    private void assertValidation(Runnable action) {
        // 执行调用方传入动作并捕获异常，供下一行核对业务错误类型和错误码。
        assertThatThrownBy(action::run)
                // 错误必须以统一 ApiException 表达，避免底层依赖异常越过业务边界。
                .isInstanceOf(ApiException.class)
                // 读取 ApiException 的稳定业务码，进一步断言其为输入校验失败。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 明确要求输入问题返回 VALIDATION_FAILED，而不是未认证、拒绝访问或依赖不可用。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
