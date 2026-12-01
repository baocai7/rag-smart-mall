// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Instant：UTC 时间、时长和租约截止时间计算。
import java.time.Instant;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 *：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.*;

// 注册由 Spring 注入的业务服务。
@Service
// 分页列出当前用户在配置桶中创建的失败商品媒体，仅返回有限文件元数据。
public class OwnedFailedMediaQueryService {
    // 失败媒体投影允许展示的 MIME 白名单。
    private static final Set<String> MIME=Set.of("image/png","image/jpeg","image/webp","application/pdf","video/mp4");
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 声明或接收 repository：失败商品媒体所有权、引用及授权仓储。
    private final FailedProductMediaRepository repository;
    // 声明或接收 properties：模块运行配置。
    private final MinioProperties properties;
    // 构造OwnedFailedMediaQueryService，保存依赖或校验数据快照，供后续业务处理使用。
    public OwnedFailedMediaQueryService(CurrentPrincipalProvider principals,FailedProductMediaRepository repository,MinioProperties properties){
        // 保存构造依赖：当前登录身份提供器。
        this.principals=principals;
        // 保存构造依赖：失败商品媒体所有权、引用及授权仓储。
        this.repository=repository;
        // 保存构造依赖：模块运行配置。
        this.properties=properties;
    }
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 只查询当前用户在配置桶内的失败商品媒体，返回有限且不包含对象位置的投影。
    public Page list(int page,int size){
        // 根据页码判断是否进入本分支（page<1||page>200||size<1||size>50）；条件触发则参数格式或边界不符合接口约定。
        if(page<1||page>200||size<1||size>50)throw new ApiException(ErrorCode.VALIDATION_FAILED,"page must be 1..200 and size 1..50.");
        // 计算并保存 actor（当前操作身份）：actor()（当前操作身份）。
        long actor=actor();
        // 根据模块运行配置判断是否进入本分支（properties.bucket()==null||properties.bucket().isBlank()）；条件触发则依赖故障，返回固定消息避免暴露内部细节。
        if(properties.bucket()==null||properties.bucket().isBlank())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"File storage scope is unavailable.");
        // 计算并保存 total（总量）：统计指定创建者与桶中的未删除失败商品媒体。
        long total=repository.countOwnedFailed(actor,properties.bucket());
        // 建立 items（本页返回条目）：将标识转换为十进制文本。
        var items=repository.findOwnedFailed(actor,properties.bucket(),page,size).stream().map(f->new Item(Long.toString(f.id()),"FAILED",f.createdAt(),f.sizeBytes(),f.contentType()!=null&&MIME.contains(f.contentType())?f.contentType():"application/octet-stream")).toList();
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor);
        // 返回Page 数据。
        return new Page(page,size,total,items);
    }
    // 重新读取当前登录用户及数据库有效权限。
    private long actor(){
        // 建立 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 数据库中的当前商品管理权限必须仍然有效；条件触发则当前数据库有效权限不足。
        if(!repository.canManageCatalog(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
        // 返回当前操作身份。
        return actor;
    }
    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(long actor){
        // 重新取得的当前身份必须等于本次原始操作身份；条件触发则当前数据库有效权限不足。
        if(actor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
    }
    // 仅包含允许展示元数据的单条文件投影。
    public record Item(String fileId,String status,Instant createdAt,long sizeBytes,String contentType){
    }
    // 一页有限条目与下一页游标或总量。
    public record Page(int page,int size,long total,List<Item> items){
        // 构造Page，保存依赖或校验数据快照，供后续业务处理使用。
        public Page{
            // 保存集合不可变副本，避免外部修改已经核验的业务快照。
            items=List.copyOf(items);
        }
    }
}
