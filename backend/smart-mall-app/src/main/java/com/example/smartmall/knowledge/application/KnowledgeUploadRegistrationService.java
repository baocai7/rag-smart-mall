// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeUploadFileService：加入调用方的知识上传事务，只允许匹配且未被引用的上传文件改变状态。
import com.example.smartmall.file.application.KnowledgeUploadFileService;
// 引入 FileRef：FileRef 提供的类型或方法支持。
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 UUID：集合、可选值及数据校验。
import java.util.UUID;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：内容 SHA-256 摘要计算。
import java.security.NoSuchAlgorithmException;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 *：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.*;

// 注册由 Spring 注入的业务服务。
@Service
// 把文件状态、知识版本、索引任务和接收审计在短事务中一致登记，提供提交结果回查。
public class KnowledgeUploadRegistrationService {
    // 声明或接收 versions：知识版本登记与内容去重仓储。
    private final KnowledgeVersionWriteRepository versions;
    // 声明或接收 jobs：知识索引任务写入仓储。
    private final KnowledgeIndexJobWriteRepository jobs;
    // 声明或接收 files：知识上传文件状态服务。
    private final KnowledgeUploadFileService files;
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;
    // 构造KnowledgeUploadRegistrationService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeUploadRegistrationService(KnowledgeVersionWriteRepository versions,KnowledgeIndexJobWriteRepository jobs,
            // 计算并保存 files（知识上传文件状态服务）：versions;this.jobs=jobs;this.files=files;this.authorization=authorization;}（知识版本登记与内容去重仓储、知识索引任务写入仓储、知识上传文件状态服务）。
            KnowledgeUploadFileService files,KnowledgeManagementAuthorization authorization){this.versions=versions;this.jobs=jobs;this.files=files;this.authorization=authorization;}
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,readOnly=true,timeout=5)
    // 上传前检查当前权限和知识源可用性。
    public void preflight(long sourceId,KnowledgeManagementAuthorization.Manager actor){
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 读取指定知识源并要求其存在且处于启用状态。
        source(sourceId,false,actor);
    }
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在短事务内预留上传元数据与后续登记凭据。
    public Ticket stage(long sourceId,KnowledgeManagementAuthorization.Manager actor,FileRef file,String trace){
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 计算并保存 source（来源数据）：source(sourceId,true,actor)（来源数据、知识源标识、当前操作身份）。
        var source=source(sourceId,true,actor);
        // 根据知识源标识判断是否进入本分支（versions.contentHashExists(sourceId,file.sha256())）；条件触发则向上层传播本次失败，避免报告业务成功。
        if(versions.contentHashExists(sourceId,file.sha256()))throw duplicate();
        // 根据本次操作用户标识判断是否进入本分支（file.actorId()!=actor.userId()）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(file.actorId()!=actor.userId())throw conflict();
        // 传入知识上传文件状态服务的索引流水线阶段，供当前对象映射或边界校验使用。
        files.stage(file);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 返回固定知识源版本和上传文件身份的登记凭据。
        return new Ticket(sourceId,source.version(),IdWorker.getId(),IdWorker.getId(),"KB"+UUID.randomUUID().toString().replace("-","").substring(0,30),file,trace);
    }
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 原子登记文件激活、知识版本、索引任务和接收审计。
    public KnowledgeFileReceptionResult register(Ticket ticket,KnowledgeManagementAuthorization.Manager actor){
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 计算并保存 source（来源数据）：上传登记预留凭据中的知识源标识。
        var source=source(ticket.sourceId(),true,actor);
        // 根据知识源乐观锁版本判断是否进入本分支（actor.userId()!=ticket.file().actorId()||source.version()!=ticket.sourceVersion()）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(actor.userId()!=ticket.file().actorId()||source.version()!=ticket.sourceVersion())throw conflict();
        // 根据知识版本登记与内容去重仓储判断是否进入本分支（versions.contentHashExists(source.id(),ticket.file().sha256())）；条件触发则向上层传播本次失败，避免报告业务成功。
        if(versions.contentHashExists(source.id(),ticket.file().sha256()))throw duplicate();
        // 计算并保存 versionNo（知识内容版本序号）：基于当前最大内容版本号分配下一版本并防止整数溢出。
        int versionNo=versions.nextVersionNo(source.id());
        // 核对当前状态后激活目标记录。
        files.activate(ticket.file());
        // 把本次分配的标识及业务字段写入对应持久化记录。
        versions.insert(ticket.versionId(),source.id(),versionNo,ticket.file().id(),ticket.file().sha256());
        // 把本次分配的标识及业务字段写入对应持久化记录。
        jobs.insert(ticket.jobId(),ticket.jobNo(),idempotency(source.id(),ticket.file().sha256()),ticket.versionId(),actor.userId());
        // 计算并保存 current（本次读取的当前状态）：重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        var current=authorization.recheck(actor);
        // 保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
        versions.auditReceived(current.userId(),current.role(),ticket.trace(),source.id(),ticket.versionId(),versionNo,ticket.file().id(),ticket.jobId(),ticket.file().sha256(),ticket.file().sizeBytes());
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 返回result(ticket,versionNo)（本次处理结果、上传登记预留凭据、知识内容版本序号）。
        return result(ticket,versionNo);
    }
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 回查文件、版本、任务及审计是否已经一起提交。
    public KnowledgeFileReceptionResult committed(Ticket ticket){
        // 根据知识版本标识判断是否进入本分支（!files.activeOwned(ticket.file())||!versions.registered(ticket.versionId(),ticket.sourceId(),ticket.file().id(),ticket.jobId(),ticket.file().actorId(),tick…）；满足时返回空值。
        if(!files.activeOwned(ticket.file())||!versions.registered(ticket.versionId(),ticket.sourceId(),ticket.file().id(),ticket.jobId(),ticket.file().actorId(),ticket.file().sha256(),ticket.trace()))return null;
        // The assigned version is immutable; read it through the receipt query rather than recalculate MAX.
        // 计算并保存 versionNo（知识内容版本序号）：直接读取已提交知识版本号，不受其他后续接收版本影响。
        int versionNo=versions.receivedVersionNo(ticket.versionId());
        // 返回result(ticket,versionNo)（本次处理结果、上传登记预留凭据、知识内容版本序号）。
        return result(ticket,versionNo);
    }
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 仅把未登记且未被引用的精确上传文件标记失败。
    public boolean abandon(FileRef file){
        // 返回仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败。
        return files.failUnregistered(file);
    }
    // 读取指定知识源并要求其存在且处于启用状态。
    private KnowledgeVersionWriteRepository.SourceState source(long id,boolean lock,KnowledgeManagementAuthorization.Manager actor){
        // 计算并保存 source（来源数据）：读取未逻辑删除的源状态，可按登记操作要求加锁。
        var source=versions.findSource(id,lock);
        // 根据来源数据判断是否进入本分支（source==null)）。
        if(source==null){
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            authorization.recheck(actor);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge source was not found.");
        }
        // 根据来源数据判断是否进入本分支（!"ENABLED".equals(source.status())）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!"ENABLED".equals(source.status()))throw conflict();
        // 返回来源数据。
        return source;
    }
    // 构造登记凭据对应的稳定接收回执。
    private KnowledgeFileReceptionResult result(Ticket t,int versionNo){
        // 返回文件接收后分配的知识源、内容版本、文件和索引任务回执。
        return new KnowledgeFileReceptionResult(t.sourceId(),t.versionId(),versionNo,t.file().id(),t.jobId(),t.jobNo(),"PENDING");
    }
    // 将知识源与内容摘要组合后再做 SHA-256，生成任务去重键。
    private byte[] idempotency(long sourceId,byte[] hash){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 返回将摘要字节转成十六进制文本。
            return MessageDigest.getInstance("SHA-256").digest((sourceId+":"+HexFormat.of().formatHex(hash)).getBytes(StandardCharsets.UTF_8));
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch(NoSuchAlgorithmException e){
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 unavailable",e);
        }
    }
    // 构造同一知识源已接收相同内容的冲突错误。
    private ApiException duplicate(){
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,"This knowledge file content has already been received for the source.");
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict(){
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload source or registration state changed.");
    }
    // 记录源版本、版本标识、任务标识与文件快照的登记凭据。
    public record Ticket(long sourceId,int sourceVersion,long versionId,long jobId,String jobNo,FileRef file,String trace){
    }
}
