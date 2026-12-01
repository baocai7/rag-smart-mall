// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeUploadCleanupRepository：当前所有者上传文件、清理任务与审计的持久化端口。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository;
// 引入 FileRow：FileRow 提供的类型或方法支持。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.FileRow;
// 引入 Task：Task 提供的类型或方法支持。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.Task;
// 引入 KnowledgeUploadFileRepository：知识上传文件状态及跨业务引用检查端口。
import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 ChronoUnit：UTC 时间、时长和租约截止时间计算。
import java.time.temporal.ChronoUnit;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Supplier：集合、可选值及数据校验。
import java.util.function.Supplier;
// 引入 Pattern：集合、可选值及数据校验。
import java.util.regex.Pattern;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 *：内容 SHA-256 摘要计算。
import java.security.*;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 *：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.*;

// 注册由 Spring 注入的业务服务。
@Service
// 在短事务内校验上传所有者、当前权限、文件指纹和租约，登记清理意图、删除预算与最终审计回执。
public class KnowledgeUploadCleanupTransactions {
    // 知识上传创建十分钟后才进入清理资格检查。
    static final Duration QUIET=Duration.ofMinutes(10),LEASE=Duration.ofSeconds(60);
    // 服务端生成对象路径的严格格式白名单，拒绝删除任意客户端路径。
    private static final Pattern KEY=Pattern.compile("knowledge/[1-9][0-9]{0,18}/[0-9]{4}/(?:0[1-9]|1[0-2])/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(?:pdf|docx|html|htm|txt)");
    // 声明或接收 repository：知识上传清理任务与回执仓储。
    private final KnowledgeUploadCleanupRepository repository;
    // 声明或接收 references：知识上传文件状态与引用仓储。
    private final KnowledgeUploadFileRepository references;
    // 声明或接收 properties：模块运行配置。
    private final MinioProperties properties;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;
    // 构造KnowledgeUploadCleanupTransactions，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeUploadCleanupTransactions(KnowledgeUploadCleanupRepository repository,KnowledgeUploadFileRepository references,MinioProperties properties,Clock clock){
        // 保存构造依赖：知识上传清理任务与回执仓储。
        this.repository=repository;
        // 保存构造依赖：知识上传文件状态与引用仓储。
        this.references=references;
        // 保存构造依赖：模块运行配置。
        this.properties=properties;
        // 保存构造依赖：可替换的时间来源。
        this.clock=clock;
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 以当前管理员为上传所有者使用标识游标查询，多读一条判断下一页并在返回前复核权限。
    public Page list(Long cursor,int limit,Supplier<Actor> authority){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 rows（数据库查询结果）：按所有者与桶使用标识游标读取有限上传条目。
        var rows=repository.listOwned(actor.id(),properties.bucket(),cursor,limit+1);
        // 计算并保存 more（是否存在下一页）：数据库查询结果中的每页条数。
        boolean more=rows.size()>limit;
        // 计算并保存 items（本页返回条目）：rows.stream().limit(limit).map(file -> view(file,repository.findTask(file.id(),false))).toList()（数据库查询结果、本轮最多返回或领取的条数、文件数据）。
        var items=rows.stream().limit(limit).map(file -> view(file,repository.findTask(file.id(),false))).toList();
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回将标识转换为十进制文本。
        return new Page(items,more?Long.toString(rows.get(limit-1).id()):null);
    }
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取权限范围内的一条业务详情。
    public View detail(long fileId,Supplier<Actor> authority){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：限定上传所有者和配置桶读取文件，可选择加锁。
        FileRow file=repository.findOwned(fileId,actor.id(),properties.bucket(),false);
        // 根据文件数据判断是否进入本分支（file==null)）。
        if(file==null){
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor,authority);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge upload was not found.");
        }
        // 计算并保存 result（本次处理结果）：读取指定文件的唯一清理任务，可选择加锁。
        View result=view(file,repository.findTask(fileId,false));
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回本次处理结果。
        return result;
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 校验领取条件后取得唯一、有限有效期的处理租约。
    public Claim claim(long fileId,String fingerprint,Supplier<Actor> authority,String trace){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：owned(fileId,actor,true)（文件标识、当前操作身份）。
        FileRow file=owned(fileId,actor,true);
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(fileId,true);
        // 核对用户确认的文件指纹，防止目标元数据已改变；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!fingerprint(file).equals(fingerprint))throw conflict();
        // 根据持久化的上传清理任务判断是否进入本分支（task!=null)）。
        if(task!=null){
            // 核对清理任务、文件所有者和当前元数据指纹完全一致。
            same(task,file,fingerprint);
            // 根据业务状态判断是否进入本分支（"COMPLETED".equals(task.status()))）。
            if("COMPLETED".equals(task.status())){
                // 要求文件已逻辑删除、无引用且有对应持久完成审计才认可重放。
                completed(file,task);
                // 计算并保存 result（本次处理结果）：view(file,task)（文件数据、持久化的上传清理任务）。
                View result=view(file,task);
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor,authority);
                // 返回绑定清理任务、文件指纹与租约 token 的领取凭据。
                return new Claim(file.id(),task.id(),actor.id(),fingerprint,null,result);
            }
            // 检查租约截止时间，拒绝过期或不属于当前持有者的操作；条件触发则当前状态或并发版本与预期不符。
            if("RUNNING".equals(task.status())&&task.leaseUntil()!=null&&task.leaseUntil().isAfter(now()))throw new ApiException(ErrorCode.STATE_CONFLICT,"Upload cleanup is already running.");
            // 要求文件处于失败态、已过静默期、元数据可信且没有任何业务引用。
            requireFailed(file);
        }
        // 进入与前述条件相反的处理路径，按此分支的状态约束继续。
        else{
            // 根据阻止执行清理的具体原因集合判断是否进入本分支（!reasons(file,null).isEmpty()）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
            if(!reasons(file,null).isEmpty())throw conflict();
            // 根据知识上传清理任务与回执仓储判断是否进入本分支（"UPLOADING".equals(file.status())&&!repository.failUploading(file.id())）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
            if("UPLOADING".equals(file.status())&&!repository.failUploading(file.id()))throw conflict();
            // 计算并保存 id（记录标识）：新分配的雪花标识。
            long id=IdWorker.getId();
            // 把本次分配的标识及业务字段写入对应持久化记录。
            repository.insert(id,file.id(),actor.id(),fingerprint,now());
            // 计算并保存 current（本次读取的当前状态）：recheck(actor,authority)（当前操作身份、每次访问时重新获取当前权限的回调）。
            Actor current=recheck(actor,authority);
            // 将明确操作、实际角色及状态变化写入审计记录。
            repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED",id,file.id(),actor.id(),current.role(),trace,"PENDING",0,null,null);
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor,authority);
            // 更新 task（持久化的上传清理任务）为读取指定文件的唯一清理任务，可选择加锁。
            task=repository.findTask(fileId,true);
        }
        // 计算并保存 token（本次清理租约的唯一凭据）：随机唯一标识。
        String token=UUID.randomUUID().toString();
        // 保存清理任务状态、租约、累计尝试次数和结果。
        repository.save(task.id(),"RUNNING",task.attempts(),token,now().plus(LEASE),null,null,null,now());
        // 计算并保存 current（本次读取的当前状态）：recheck(actor,authority)（当前操作身份、每次访问时重新获取当前权限的回调）。
        Actor current=recheck(actor,authority);
        // 将明确操作、实际角色及状态变化写入审计记录。
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED",task.id(),file.id(),actor.id(),current.role(),trace,"RUNNING",task.attempts(),null,null);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回绑定清理任务、文件指纹与租约 token 的领取凭据。
        return new Claim(file.id(),task.id(),actor.id(),fingerprint,token,null);
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 锁定精确文件与清理任务，校验所有者、指纹、token 和租约期限后才返回对象地址。
    public Address validate(Claim claim,Supplier<Actor> authority){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：本 worker 持有的任务领取凭据中的文件标识。
        FileRow file=owned(claim.fileId(),actor,true);
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(file.id(),true);
        // 核验任务租约 token、所有者和有效期，拒绝旧持有者继续删除。
        fenced(claim,file,task,actor);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回Address 数据。
        return new Address(file.bucket(),file.key());
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
    public boolean reserveDelete(Claim claim,Supplier<Actor> authority,String trace){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：本 worker 持有的任务领取凭据中的文件标识。
        FileRow file=owned(claim.fileId(),actor,true);
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(file.id(),true);
        // 核验任务租约 token、所有者和有效期，拒绝旧持有者继续删除。
        fenced(claim,file,task,actor);
        // 计算并保存 current（本次读取的当前状态）：recheck(actor,authority)（当前操作身份、每次访问时重新获取当前权限的回调）。
        Actor current=recheck(actor,authority);
        // 根据累计物理删除尝试次数判断是否进入本分支（task.attempts()>=3)）。
        if(task.attempts()>=3){
            // 保存清理任务状态、租约、累计尝试次数和结果。
            repository.save(task.id(),"REVIEW_REQUIRED",task.attempts(),null,null,null,"DELETE_BUDGET_EXHAUSTED",null,now());
            // 将明确操作、实际角色及状态变化写入审计记录。
            repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED",task.id(),file.id(),actor.id(),current.role(),trace,"REVIEW_REQUIRED",task.attempts(),null,"DELETE_BUDGET_EXHAUSTED");
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor,authority);
            // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
            return false;
        }
        // 保存清理任务状态、租约、累计尝试次数和结果。
        repository.save(task.id(),"RUNNING",task.attempts()+1,claim.token(),now().plus(LEASE),null,null,null,now());
        // 更新 current（本次读取的当前状态）为recheck(actor,authority)（当前操作身份、每次访问时重新获取当前权限的回调）。
        current=recheck(actor,authority);
        // 将明确操作、实际角色及状态变化写入审计记录。
        repository.audit("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED",task.id(),file.id(),actor.id(),current.role(),trace,"RUNNING",task.attempts()+1,null,null);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
        return true;
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
    public View complete(Claim claim,String outcome,Supplier<Actor> authority,String trace){
        // 根据已证实的对象清理结果判断是否进入本分支（!Set.of("DELETE_CONFIRMED","ABSENT_CONFIRMED").contains(outcome)）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!Set.of("DELETE_CONFIRMED","ABSENT_CONFIRMED").contains(outcome))throw conflict();
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：本 worker 持有的任务领取凭据中的文件标识。
        FileRow file=owned(claim.fileId(),actor,true);
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(file.id(),true);
        // 核验任务租约 token、所有者和有效期，拒绝旧持有者继续删除。
        fenced(claim,file,task,actor);
        // 根据知识上传清理任务与回执仓储判断是否进入本分支（!repository.markDeleted(file.id(),now())）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!repository.markDeleted(file.id(),now()))throw conflict();
        // 保存清理任务状态、租约、累计尝试次数和结果。
        repository.save(task.id(),"COMPLETED",task.attempts(),null,null,outcome,null,now(),now());
        // 计算并保存 current（本次读取的当前状态）：recheck(actor,authority)（当前操作身份、每次访问时重新获取当前权限的回调）。
        Actor current=recheck(actor,authority);
        // 将明确操作、实际角色及状态变化写入审计记录。
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",task.id(),file.id(),actor.id(),current.role(),trace,"COMPLETED",task.attempts(),outcome,null);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回限定上传所有者和配置桶读取文件，可选择加锁。
        return view(repository.findOwned(file.id(),actor.id(),properties.bucket(),false),repository.findTask(file.id(),false));
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 异常后回查持久完成审计，防止响应丢失造成重复删除。
    public View completedIfRecorded(Claim claim,Supplier<Actor> authority){
        // 计算并保存 actor（当前操作身份）：打开私有对象输入流，调用者负责关闭。
        Actor actor=authority.get();
        // 计算并保存 file（文件数据）：本 worker 持有的任务领取凭据中的文件标识。
        FileRow file=owned(claim.fileId(),actor,false);
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(file.id(),false);
        // 根据业务状态判断是否进入本分支（task==null||!"COMPLETED".equals(task.status()))return null;）；满足时返回空值。
        if(task==null||!"COMPLETED".equals(task.status()))return null;
        // 核对清理任务、文件所有者和当前元数据指纹完全一致。
        same(task,file,claim.fingerprint());
        // 要求文件已逻辑删除、无引用且有对应持久完成审计才认可重放。
        completed(file,task);
        // 计算并保存 result（本次处理结果）：view(file,task)（文件数据、持久化的上传清理任务）。
        View result=view(file,task);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor,authority);
        // 返回本次处理结果。
        return result;
    }

    /** Internal release of one exact lease; no new deletion authority is granted. */
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 只释放精确匹配的旧租约，保留失败分类并按剩余预算回到待处理或人工复核。
    public void defer(Claim claim,String error,String trace){
        // 根据稳定失败分类判断是否进入本分支（!Set.of("DEPENDENCY_UNAVAILABLE","ACCESS_DENIED","STATE_CONFLICT").contains(error)）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!Set.of("DEPENDENCY_UNAVAILABLE","ACCESS_DENIED","STATE_CONFLICT").contains(error))throw conflict();
        // 计算并保存 file（文件数据）：限定上传所有者和配置桶读取文件，可选择加锁。
        FileRow file=repository.findOwned(claim.fileId(),claim.owner(),properties.bucket(),true);
        // 根据文件数据判断是否进入本分支（file==null)return;）。
        if(file==null)return;
        // 计算并保存 task（持久化的上传清理任务）：读取指定文件的唯一清理任务，可选择加锁。
        Task task=repository.findTask(file.id(),true);
        // 检查任务 token，旧租约持有者不得继续操作。
        if(task==null||task.id()!=claim.taskId()||!"RUNNING".equals(task.status())||!Objects.equals(task.token(),claim.token()))return;
        // 计算并保存 status（业务状态）：持久化的上传清理任务中的累计物理删除尝试次数。
        String status=task.attempts()>=3?"REVIEW_REQUIRED":"PENDING";
        // 保存清理任务状态、租约、累计尝试次数和结果。
        repository.save(task.id(),status,task.attempts(),null,null,null,error,null,now());
        // 将明确操作、实际角色及状态变化写入审计记录。
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_DEFERRED",task.id(),file.id(),claim.owner(),null,trace,status,task.attempts(),null,error);
    }

    // 限定当前所有者与配置桶读取文件，禁止客户端选择他人对象。
    private FileRow owned(long id,Actor actor,boolean lock){
        // 根据当前操作身份判断是否进入本分支（actor==null||actor.id()<=0）；条件触发则缺少有效登录身份。
        if(actor==null||actor.id()<=0)throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        // 计算并保存 file（文件数据）：限定上传所有者和配置桶读取文件，可选择加锁。
        FileRow file=repository.findOwned(id,actor.id(),properties.bucket(),lock);
        // 根据文件数据判断是否进入本分支（file==null）；条件触发则授权范围内未找到目标。
        if(file==null)throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge upload was not found.");
        // 返回文件数据。
        return file;
    }
    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private Actor recheck(Actor actor,Supplier<Actor> authority){
        // 计算并保存 current（本次读取的当前状态）：打开私有对象输入流，调用者负责关闭。
        Actor current=authority.get();
        // 根据本次读取的当前状态判断是否进入本分支（current.id()!=actor.id()）；条件触发则当前数据库有效权限不足。
        if(current.id()!=actor.id())throw new ApiException(ErrorCode.ACCESS_DENIED,"Current knowledge cleanup permission is required.");
        // 返回本次读取的当前状态。
        return current;
    }
    // 核对清理任务、文件所有者和当前元数据指纹完全一致。
    private void same(Task task,FileRow file,String fingerprint){
        // 核对用户确认的文件指纹，防止目标元数据已改变；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(task.fileId()!=file.id()||task.owner()!=file.owner()||!task.fingerprint().equals(fingerprint)||!fingerprint(file).equals(fingerprint))throw conflict();
    }
    // 要求文件处于失败态、已过静默期、元数据可信且没有任何业务引用。
    private void requireFailed(FileRow file){
        // 已有业务引用时必须保护文件，禁止清理；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(file.deletedAt()!=null||!"FAILED".equals(file.status())||!metadata(file)||file.createdAt().isAfter(now().minus(QUIET))||references.hasReferences(file.id(),file.key()))throw conflict();
    }
    // 核验任务租约 token、所有者和有效期，拒绝旧持有者继续删除。
    private void fenced(Claim claim,FileRow file,Task task,Actor actor){
        // 检查租约截止时间，拒绝过期或不属于当前持有者的操作；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(task==null||task.id()!=claim.taskId()||actor.id()!=claim.owner()||!"RUNNING".equals(task.status())||!Objects.equals(task.token(),claim.token())||task.leaseUntil()==null||!task.leaseUntil().isAfter(now()))throw conflict();
        // 核对清理任务、文件所有者和当前元数据指纹完全一致。
        same(task,file,claim.fingerprint());
        // 要求文件处于失败态、已过静默期、元数据可信且没有任何业务引用。
        requireFailed(file);
    }
    // 要求文件已逻辑删除、无引用且有对应持久完成审计才认可重放。
    private void completed(FileRow file,Task task){
        // 已有业务引用时必须保护文件，禁止清理；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!"DELETED".equals(file.status())||file.deletedAt()==null||!metadata(file)||references.hasReferences(file.id(),file.key())||!repository.hasCompletionReceipt(task.id(),file.id()))throw conflict();
    }
    // 把文件与清理任务投影成不包含私有存储路径的管理视图。
    private View view(FileRow file,Task task){
        // 计算并保存 reasons（阻止执行清理的具体原因集合）：reasons(file,task)（阻止执行清理的具体原因集合、文件数据、持久化的上传清理任务）。
        var reasons=reasons(file,task);
        // 返回不暴露私有路径的上传清理视图。
        return new View(Long.toString(file.id()),file.filename(),file.contentType(),file.sizeBytes(),file.status(),file.createdAt(),
                // 传入持久化的上传清理任务的业务状态，供当前对象映射或边界校验使用。
                task==null?"NOT_REQUESTED":task.status(),task==null?0:task.attempts(),task==null?null:task.outcome(),task==null?null:task.error(),reasons.isEmpty(),List.copyOf(reasons),
                // 对文件身份、内容和元数据计算指纹，绑定本次明确清理确认。
                fingerprint(file),file.createdAt()==null?null:file.createdAt().plus(QUIET),task!=null&&"RUNNING".equals(task.status())?task.leaseUntil():null);
    }
    // 汇总阻止清理的状态、静默期、引用和元数据约束。
    private List<String> reasons(FileRow file,Task task){
        // 建立 reasons（阻止执行清理的具体原因集合）：可变结果列表。
        var reasons=new ArrayList<String>();
        // 根据文档元数据判断是否进入本分支（!metadata(file))reasons.add("INVALID_METADATA");）。
        if(!metadata(file))reasons.add("INVALID_METADATA");
        // 根据逻辑删除时间判断是否进入本分支（file.deletedAt()!=null||!("FAILED".equals(file.status())||"UPLOADING".equals(file.status())))reasons.add("FILE_STATE_PROTECTED");）。
        if(file.deletedAt()!=null||!("FAILED".equals(file.status())||"UPLOADING".equals(file.status())))reasons.add("FILE_STATE_PROTECTED");
        // 根据创建时间判断是否进入本分支（file.createdAt()==null||file.createdAt().isAfter(now().minus(QUIET)))reasons.add("QUIET_PERIOD");）。
        if(file.createdAt()==null||file.createdAt().isAfter(now().minus(QUIET)))reasons.add("QUIET_PERIOD");
        // 已有业务引用时必须保护文件，禁止清理。
        if(references.hasReferences(file.id(),file.key()))reasons.add("REFERENCED");
        // 检查租约截止时间，拒绝过期或不属于当前持有者的操作。
        if(task!=null&&"RUNNING".equals(task.status())&&task.leaseUntil()!=null&&task.leaseUntil().isAfter(now()))reasons.add("CLEANUP_RUNNING");
        // 返回阻止执行清理的具体原因集合。
        return reasons;
    }
    // 校验对象键、业务类型、大小和摘要等文件身份元数据。
    private boolean metadata(FileRow file){
        // 返回文件数据中的记录标识。
        return file.id()>0&&file.owner()>0&&Objects.equals(file.bucket(),properties.bucket())&&KEY.matcher(file.key()).matches()&&file.sizeBytes()>0&&file.sizeBytes()<=10L*1024*1024&&file.sha256().length==32&&file.createdAt()!=null;
    }
    // 对文件身份、内容和元数据计算指纹，绑定本次明确清理确认。
    static String fingerprint(FileRow file){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 计算并保存 digest（SHA-256 摘要累积器）：SHA-256 摘要算法实例。
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            // 逐项处理将标识转换为十进制文本，当前项为 value（待校验值）。
            for(String value:List.of(Long.toString(file.id()),Long.toString(file.owner()),file.bucket(),file.key(),file.filename(),file.contentType(),Long.toString(file.sizeBytes()),HexFormat.of().formatHex(file.sha256()),String.valueOf(file.createdAt()))){
                // 计算并保存 bytes（待比对字节数据）：value.getBytes(StandardCharsets.UTF_8)（待校验值）。
                byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
                // 把本次字节加入 SHA-256 累积摘要。
                digest.update((bytes.length+":").getBytes(StandardCharsets.US_ASCII));
                // 把本次字节加入 SHA-256 累积摘要。
                digest.update(bytes);
            }
            // 返回将摘要字节转成十六进制文本。
            return HexFormat.of().formatHex(digest.digest());
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch(NoSuchAlgorithmException exception){
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 unavailable",exception);
        }
    }
    // 读取 UTC 时间用于数据库状态或租约比较。
    private LocalDateTime now(){
        // 返回LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)（可替换的时间来源）。
        return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict(){
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload cleanup state changed or the file is protected.");
    }
    // 从当前数据库授权取得的用户与有效角色。
    public record Actor(long id,String role){
    }
    // 通过授权和租约校验后才可访问的桶与对象键。
    public record Address(String bucket,String key){
    }
    // 绑定文件、任务、所有者、指纹与 token 的清理领取凭据。
    public record Claim(long fileId,long taskId,long owner,String fingerprint,String token,View completed){
    }
    // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadView",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE)
    // 上传清理状态、阻断原因和确认指纹的对外投影。
    public record View(String fileId,String filename,String contentType,long sizeBytes,String uploadState,LocalDateTime createdAt,String cleanupState,int deleteAttemptCount,
                       // 声明或接收 outcome：已证实的对象清理结果；errorCode：稳定业务错误码；eligible：eligible；protections：protections；fingerprint：绑定文件身份和元数据的清理指纹；eligibleAfter：eligibleAfter；retryAfter：retryAfter。
                       String outcome,String errorCode,boolean eligible,List<String> protections,String fingerprint,LocalDateTime eligibleAfter,LocalDateTime retryAfter){}
    // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadPage",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE)
    // 一页有限条目与下一页游标或总量。
    public record Page(List<View> items,String nextCursor){
    }
}
