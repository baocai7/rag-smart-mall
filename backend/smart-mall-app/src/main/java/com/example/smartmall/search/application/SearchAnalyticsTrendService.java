// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入SearchAnalyticsTrendPoint，用于一天的搜索量、无结果量、降级量、不可用量与平均响应耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入SearchAnalyticsTrendRepository，用于按日期聚合搜索统计并核验管理权限的存储端口。
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
// 引入ApiException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ApiException;
// 引入ErrorCode，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ErrorCode;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入LocalDate，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDate;
// 引入DateTimeParseException，表达UTC业务时间、日期范围或持续时间。
import java.time.format.DateTimeParseException;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入哈希映射，按文档或商品标识归并结果。
import java.util.HashMap;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入Isolation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Isolation;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 按最多90天的闭区间查询每日搜索统计，并为没有搜索的日期补齐零值数据。
public class SearchAnalyticsTrendService {
    // 每日趋势允许查询的最长闭区间为90天。
    private static final int MAX_RANGE_DAYS = 90;
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final SearchAnalyticsTrendRepository repository;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;

    // 注入SearchAnalyticsTrendService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public SearchAnalyticsTrendService(SearchAnalyticsTrendRepository repository,
            // 声明或传递principals（当前登录主体提供者），保持调用参数与当前业务范围一致。
            CurrentPrincipalProvider principals) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
        // 保存当前登录主体提供者，供该对象后续业务步骤使用。
        this.principals = principals;
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 查询并补齐连续日期的搜索统计，区间最多90天。
    public List<SearchAnalyticsTrendPoint> daily(String fromValue, String toValue) {
        // 取得区间开始或批次起点：解析必填ISO日期，缺失或格式错误时拒绝请求。
        LocalDate from = parseDate(fromValue, "from");
        // 取得区间结束：解析必填ISO日期，缺失或格式错误时拒绝请求。
        LocalDate to = parseDate(toValue, "to");
        // 核验区间开始或批次起点、区间结束之间的约束，条件不满足时按当前分支拒绝或处理。
        if (from.isAfter(to) || from.plusDays(MAX_RANGE_DAYS - 1L).isBefore(to)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation("from and to must define an inclusive range of at most 90 days.");
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor = authorize();
            // 建立byDate，按业务标识或字段名归并后续数据。
            Map<LocalDate, SearchAnalyticsTrendPoint> byDate = new HashMap<>();
            // 按固定批大小分段处理完整知识快照，控制一次ES请求的文档数量。
            for (SearchAnalyticsTrendPoint point : repository.findDailyTrends(from, to)) {
                // 传递统计日期，用于当前结果组装或下一步核验。
                byDate.put(point.date(), point);
            }
            // 创建可追加的当前业务处理结果，按本步骤处理顺序收集数据。
            List<SearchAnalyticsTrendPoint> result = new ArrayList<>();
            // 按固定批大小分段处理完整知识快照，控制一次ES请求的文档数量。
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                result.add(byDate.getOrDefault(date, new SearchAnalyticsTrendPoint(date, 0, 0, 0, 0, 0)));
            }
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回当前业务处理结果的不可变副本，避免调用方修改内部结果。
            return List.copyOf(result);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor) {
        // 复查期间主体已变化时拒绝返回，避免使用不同用户的授权完成请求。
        if (authorize() != actor) {
            // 当前主体不再具备所需权限，停止操作。
            throw denied();
        }
    }

    // 从当前登录主体取出用户ID，并通过SQL重新核验当前操作权限。
    private long authorize() {
        // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 重新从SQL核验当前用户角色和权限，撤销后立即拒绝继续操作。
        if (!repository.mayManage(actor)) {
            // 当前主体不再具备所需权限，停止操作。
            throw denied();
        }
        // 返回当前操作用户标识。
        return actor;
    }

    // 构造固定的无权限错误，避免暴露底层权限表细节。
    private ApiException denied() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Search analytics are currently unavailable.");
    }

    // 解析必填ISO日期，缺失或格式错误时拒绝请求。
    private LocalDate parseDate(String value, String field) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " is required and must be an ISO-8601 date.");
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 返回本步骤结果：解析必填ISO日期，缺失或格式错误时拒绝请求。
            return LocalDate.parse(value.trim());
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (DateTimeParseException exception) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be an ISO-8601 date.");
        }
    }

    // 把字段格式或范围错误映射为统一的参数校验异常。
    private ApiException validation(String message) {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
