# EasyLive 面试知识库与代码追问

整理日期：2026-11-11。结合现有简历中的“音视频点播与弹幕交互平台”描述，核对 EasyLive 后端与当前前端后整理。

本资料先分析该项目值得讲的重点难点，再给口述回答、代码实现与追问边界。它不是生产可靠性验收报告。本次没有修改 EasyLive 业务代码，没有启动服务、运行转码、重跑测试或访问业务数据库；代码片段标为简化示意时，不能直接复制运行。

## 一 先分析清楚这个项目应该讲什么

### 1 简历的三条描述如何对应源码

| 简历描述 | 当前代码能确认的实现 | 面试需要注意的边界 |
| --- | --- | --- |
| 分片上传与断点续传、FileChannel.transferTo 合并、FFmpeg 与 HLS | 前端按 5MB 顺序切片；Redis 保存任务；服务端按编号落盘；后台合并并调用 FFmpeg 生成播放列表和 TS | 当前前端每次创建新上传任务并从 0 开始，不能宣称已完成刷新后的断点恢复；上传重试、完整性与并发保护也不完整 |
| Redis 队列缓冲播放，按视频聚合后批量更新 MySQL；心跳与 TTL 在线人数 | LPUSH/RPOP；单播放消费者用 Map 累加，按不同视频数阈值或队列取空落库；设备键过期后减人数 | 聚合后仍按视频逐条 UPDATE；队列取走无 ACK；内存增量在宕机时可能丢；在线人数是近似值 |
| ES 多字段搜索高亮、ZSet 热搜、条件更新校验投币余额 | multiMatch 查标题与标签；标题高亮；ZINCRBY 累加热词；投币 SQL 带余额非负条件 | 当前标题用 standard，不是 IK；没有 RRF 和向量检索；余额不为负不等于整个投币请求完全幂等 |

现有两份简历对这个项目的三条描述一致。建议将“断点续传”收窄为可证实的“分片上传与临时进度管理”；如果保留原词，必须能指出续传查询接口、上传标识恢复和前端跳过已传片的实际实现，当前核对的上传页面没有这些完整动作。

### 2 最值得准备的六条主线

| 优先级 | 主线 | 真正的技术问题 | 应当会解释的机制 |
| --- | --- | --- | --- |
| P0 | 大文件上传与合并 | 一个视频需要跨多个请求保存进度并按顺序合并 | 上传 ID、用户隔离、Redis TTL、编号文件、FileChannel |
| P0 | 异步转码与播放 | 慢转码不能占着 HTTP 请求；处理后还需要可播放资源 | Redis List、后台消费者、FFmpeg、状态机、m3u8 与 TS |
| P0 | 播放统计聚合 | 高频播放写入同一数据库行，往返和热点更新多 | videoId → count 的 Map、聚合、事务落库、失败回填 |
| P1 | 在线人数 | 用户离开不一定主动通知，如何判断离线 | 设备心跳键、TTL、过期监听；误差与并发边界 |
| P1 | 搜索与热榜 | 关键词匹配、相关性、排序与热度统计 | ES multiMatch、高亮、from/size、Redis ZSet |
| P1 | 投币事务 | 并发扣款不能扣成负数，多个表要一起成功 | 条件 UPDATE、影响行数、事务、重复请求约束 |

弹幕、审核、登录态作为补充。不要把 CRUD 接口数量当作主要难点，也不要把商城项目的 Outbox、租约、RRF 和 JWT 直接套到 EasyLive 上。

### 3 这个项目与商城最大的区别

| 方面 | EasyLive 当前实现 | RAG 商城已核对的实现 |
| --- | --- | --- |
| 主要数据访问 | MyBatis Mapper 与 XML | 核心链路主要 Spring JDBC |
| 构建版本 | Java 8 编译目标、Spring Boot 2.7.18 | Java 21、Spring Boot 3 |
| 登录态 | 随机 token 与 Redis 服务端状态 | JWT 访问令牌与刷新会话等 |
| 搜索 | 关键词、多字段、高亮、热榜 | 商品或知识的混合检索等 |
| 异步任务 | Redis List 消费，现有 ACK 与恢复不足 | 商品 Outbox、租约、版本与有限重试 |
| 并发正确性 | 重点讲余额条件更新；其他环节仍有边界 | 订单唯一约束、摘要、库存事务等 |

**复习目标：** 讲清“实现了什么、为什么这样做、具体怎么写、还没保证什么”。有边界可以明确说明，不能把改进设计描述成已经落地。

## 二 项目介绍与切入

### Q01 请介绍一下 EasyLive 项目。

**可以直接说：**

这是一个音视频点播和弹幕交互项目，主要包括视频上传发布、后台转码审核、在线播放、搜索和用户互动。后端采用 Spring Boot、MyBatis、MySQL、Redis 和 Elasticsearch，视频处理使用 FFmpeg。

我重点准备两条链路：一条是大视频分片上传后异步合并转码，生成 m3u8 和 TS 供播放器按片请求；另一条是播放事件先进入 Redis 队列，再按视频聚合更新数据库，减少同一视频的重复计数写入。在线人数、搜索热榜和投币事务是补充重点。

**个人职责：** 如果是学习改造项目，要补充真实来源与自己的改动，不要自动把全项目都说成从零独立设计。

### Q02 你负责或改过哪些部分？

**回答方式：** 先给出实际负责范围，再选一处自己能对照代码讲清的改动。当前代码可选的内容包括 FileChannel 合并、播放计数聚合、播放消费者职责统一、Mapper 条件更新和回归测试。是否亲手编写、提出或测试这些改动，必须按实际经历说。

**示例结构：**

“我主要学习和调整上传、转码与统计链路。以播放统计为例，当前是先排队，再由一个消费者处理同一事件的统计副作用，并按视频聚合计数。我负责过的具体操作是……，发现的现象是……，修改后用……验证。”

不要只说“我看业务是否符合需求”，要能具体到一次操作、一个判断或一条 SQL。

### Q03 common、web、admin 是微服务吗？

**可以直接说：**

这是 Maven 多模块项目。common 放公共实体、Mapper、Service 和工具，web 面向用户端，admin 面向管理端。模块化和拆成多个可运行应用，不自动等于完整微服务架构；不能仅因为有三个目录就说做了注册发现、网关和分布式事务。

### Q04【P0】项目最有代表性的难点选哪个讲？

**推荐主答案：**

我会先讲上传到可播放这条链路。上传是很多次 HTTP 请求，需要保存任务进度，服务端再按编号合并；FFmpeg 转码较慢，所以由后台消费者处理，文件转码结果会影响稿件是否能进入待审核状态。这里需要分清上传完成、转码完成和审核通过，不能把它们当成一个成功状态。

如果面试官更关注 Java 后端和数据库，就讲播放计数聚合或投币条件更新。问题经历要选自己确实参与过的，不必把每个已知缺陷都包装成亲自排查过的故事。

### Q05 这个项目相比商城补充了什么能力？

**可以直接说：**

商城更多是导购、知识检索和交易正确性；EasyLive 更适合讲大文件、多阶段文件处理、外部进程调用、媒体播放和统计聚合。这两类项目在面试里可以互补，但实现机制要分别说，尤其不能把 EasyLive 的简单 Redis 队列说成商城的可靠 Outbox。

## 三 大文件上传与合并

### 图一 上传与播放切片是两件事

```mermaid
flowchart LR
    A[原始大视频] --> B[浏览器按字节切成上传块]
    B --> C[多次 HTTP 上传到临时目录]
    C --> D[后台按编号合并完整文件]
    D --> E[FFmpeg 编码并切出媒体片段]
    E --> F[m3u8 播放列表和 TS]
    F --> G[播放器按媒体时间拉片播放]
```

### Q06【P0】上传从前端到后端怎么走？

**可以直接说：**

前端先按文件大小计算分片数，调用预上传接口取得上传标识；后端创建临时目录，并在 Redis 中保存文件名、分片总数、当前索引和累计大小等信息。之后前端每次提交 file、chunkIndex 和 updateId，后端按用户与上传标识读状态，将分片保存为编号文件，再更新 Redis 进度。用户提交发布后，后台任务负责后续合并和转码。

**源码：** [FileController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/FileController.java:156)、[RedisComponent](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/RedisComponent.java:97)。

### Q07 为什么分片？上传分片和 HLS 切片一样吗？

**可以直接说：**

上传分片把大文件拆成较小的请求，便于展示进度和控制单次传输规模；播放切片是 FFmpeg 按媒体结构生成可供播放器请求的片段。两者目标、切分依据和文件格式都不同。上传块通常必须先合并，不能拿任意上传字节块当 TS 直接播放。

**边界：** 分片为局部重传提供基础，但项目还需要实际的重试和恢复逻辑，不能只切了块就宣称已具备所有续传能力。

### Q08 前端具体怎么切片、并行上传了吗？

当前页面 chunkSize 是 `5 * 1024 * 1024`，分片总数是向上取整。循环内 await 每一片，所以当前是顺序上传，不是多分片并行。

```javascript
// 根据当前页面压缩的示意
const chunks = Math.max(1, Math.ceil(file.size / chunkSize))
for (let i = 0; i < chunks; i += 1) {
  const chunk = file.slice(i * chunkSize, Math.min(file.size, (i + 1) * chunkSize))
  await uploadVideo({ file: chunk, chunkIndex: i, updateId })
}
```

**源码：** [UploadPublish.vue](/Users/ahs/vue3/easylive-frontend/src/views/UploadPublish.vue:486)。

### Q09 上传标识谁生成？有什么作用？

**可以直接说：**

后端生成随机上传标识，Redis key 组合用户 ID 与上传标识，把一次上传的临时状态隔离开。一个用户上传两个视频可以有不同任务，其他用户也不能仅凭一个上传标识读取到当前用户的状态。任务默认一天过期，分片成功后会刷新有效期。

**补充：** 随机标识不是文件内容哈希，因此当前不能据此做同文件秒传，也不能自动识别用户重新选择了同一个文件。

### Q10 Redis 为什么存上传状态？是不是多实例就能随便切换？

**可以直接说：**

上传有很多请求，需要跨请求保存进度，而且状态是临时数据，Redis 的共享访问和 TTL 比单 JVM 内存更合适。但这里只共享了元数据，分片文件仍保存在应用服务器本地目录。多实例如果没有共享存储或任务路由，下一台机器即使读到 Redis，也可能找不到上一台落的分片。

**不要说：** “用了 Redis 就已经完整支持分布式上传”。共享状态和共享文件是两件事。

### Q11【P0】后端怎么检查分片序号？完整可靠吗？

当前核心判断是：

```java
if ((chunkIndex - 1) > uploading.getChunkIndex()
        || chunkIndex > uploading.getChunks() - 1) {
    throw new BusinessException("分片索引错误！");
}
```

正常页面按 0、1、2 顺序发送，它能拒绝部分向前跳片和上界越界。但初始 chunkIndex 是零，没有显式负数检查，重复片和旧片也不被统一排除；起始直接传一也不能被这段判断可靠拒绝。因此不能说它已严格证明所有分片连续、没有空洞。

**可以口述：** 当前按序上传并做索引检查，但这部分不是完整的分片状态机。更严谨需要上下界校验、已完成集合或位图，并在合并前按声明总片数检查文件齐全。

### Q12 同一片重传两次，代码是不是幂等？

**当前事实：** 同名编号文件可能被覆盖，但代码每次都会把 file.getSize 加到累计大小，并将当前索引改为本次索引。重复上传可能重复计数，旧片重传还可能让进度回退。GET、落盘和 SET 也没有整体并发原子保护。

**面试回答：** 文件名相同不等于整个上传操作幂等。可以后续记录每片大小和哈希，首次成功才计数，重复片核对一致后复用；并发更新要有原子元数据策略。这里描述的是改进，不是现有代码已经实现。

### Q13【P0】断网、刷新以后能从断点继续吗？

**如实回答：**

后端保存了任务标识与临时进度，为恢复提供了基础。但当前前端上传函数每次都预上传创建任务，再从第零片循环，没有看到完整的已上传片查询、标识持久恢复和跳过已传片逻辑，因此不能把当前页面说成已实现刷新后的断点续传。

**如果继续问怎么补：** 保存文件指纹和 uploadId，服务端提供已完成分片查询，前端重新选择匹配文件后只上传缺失片；合并前复核总片数、字节数或哈希，再配并发控制与过期清理。

### Q14 文件大小限制怎样检查？有没有漏洞？

**当前实现：** 接口先比较已累计大小是否大于配置，再落本片并累加；没有在该判断中先计算“累计大小加本片大小”。因此最后一片可能让文件越过上限，重复片累加也会干扰判断。预上传声明的分片数等参数还需要更严格的范围约束。

**可以口述：** 当前有大小控制，但不能说边界已经完备。应在接受片之前检查预计总量，结合每片记录避免重复计数，最终合并再校验总大小。服务层也应有必要校验，不能只依赖浏览器限制。

### Q15【P0】FileChannel.transferTo 合并怎么写？为什么可能更快？

```java
// 当前合并机制的简化示意
try (FileChannel out = new FileOutputStream(target, false).getChannel()) {
    for (int i = 0; i < count; i++) {
        try (FileChannel in = new FileInputStream(chunkPath(i)).getChannel()) {
            long position = 0;
            long size = in.size();
            while (position < size) {
                long n = in.transferTo(position, size - position, out);
                if (n <= 0) break;
                position += n;
            }
        }
    }
}
```

按编号逐个打开文件，不依赖 listFiles 返回顺序；transferTo 可能利用操作系统优化的数据传输路径，减少自己用小缓冲区循环搬运的开销。但它不保证一次就传完，也不保证任何系统、任何文件通道组合都是“绝对零拷贝”。参考 [Java 8 FileChannel 文档](https://docs.oracle.com/javase/8/docs/api/java/nio/channels/FileChannel.html)。

**源码：** [VideoInfoPostServiceImpl.union](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoPostServiceImpl.java:332)。

### Q16 合并怎么保证完整？457ms 到 171ms 能写吗？

**完整性边界：** 当前遍历数量来自目录项数，而不是严格按上传声明的 chunks 清单；遇到 transferTo 返回非正数会 break，没有最后验证整片是否传够；finally 中还有源文件删除动作。因此不能承诺失败后分片一定保留、可无损重试。更严谨应先核对分片清单和总大小，写临时目标，校验成功后再提交产物并清理。

**性能边界：** 500MB 的 457ms 到 171ms 目前见于源码注释和旧笔记，本次没有发现可复现基准与原始样本，也没有重测。不建议背成严格性能结论，更不能称为 P95。可以讲采用了 transferTo，若要写数字先补可复现测量和内容一致性验证。

## 四 异步转码 状态流转与播放

### 图二 发布不是立刻可播放

```mermaid
flowchart TB
    A[用户提交稿件] --> B[保存稿件与文件记录]
    B --> C[任务写 Redis List]
    C --> D[后台消费一个文件任务]
    D --> E[复制上传目录，合并文件]
    E --> F[探测时长和编码，调用 FFmpeg]
    F -->|成功| G[文件转码成功]
    F -->|异常| H[文件转码失败]
    G --> I{同稿件所有文件是否完成}
    I -->|全部成功| J[稿件进入待审核]
    H --> K[稿件转码失败]
    J --> L{管理员审核}
    L -->|通过| M[写正式发布数据，供播放检索]
    L -->|拒绝| N[审核不通过]
```

### Q17【P0】为什么转码要异步？

**可以直接说：**

合并和转码包含磁盘 IO、视频编码与外部进程等待，可能远比普通接口慢。如果同步等完，HTTP 请求和服务器处理线程会长期占用。项目提交时先保存稿件并排入待转码队列，接口不用等 FFmpeg 完成；后台消费后更新处理状态，用户再查看结果。

**代码入口：** [saveVideoInfo](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoPostServiceImpl.java:172)。

### Q18 具体用 @Async、线程池还是别的？

**可以直接说：**

转码不是靠 @Async 调用，而是在 ExecuteQueueTask 初始化时，向两线程固定池提交长期消费循环。当前一个循环消费转码队列，另一个循环消费播放事件，队列空时休眠一千五百毫秒。虽然池里有两个线程，也不能说同时有两个转码工作者。

**源码：** [ExecuteQueueTask](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/task/ExecuteQueueTask.java:29)。线程数和职责要从长期任务实际占用看，不只是读一个线程池数字。

### Q19 Redis List 如何当队列？能保证任务不丢吗？

**可以直接说：**

生产者 LPUSH，消费者 RPOP，从相反两端操作形成先进先出的取出顺序。转码任务取出后就从队列消失，当前没有 ACK、处理中队列和超时重领机制。服务恰好在弹出后、处理完成前崩溃，任务可能丢失，因此不能称为可靠消息队列或保证恰好一次。

多消费者时，取出顺序也不等于完成顺序。后续可以评估带确认与恢复的机制，但那是改进。

### Q20 稿件入库和写 Redis 队列在同一事务吗？

**当前事实：** saveVideoInfo 有 MySQL 本地事务，但方法内部直接调用 Redis 入队，Redis 不参加 MySQL 原子提交。可能数据库最终回滚但队列任务已被取走，或者数据库成功而 Redis 写失败。RedisUtils 某些方法捕获异常返回 false，上层也未统一检查成功结果。

**可以口述：** 当前是简单异步队列实现，不能保证数据库与 Redis 双写原子。要求可靠时可引入数据库任务表或 Outbox，先同事务保存任务，再异步投递；不要声称 EasyLive 现有代码已经这么做。

### Q21【P0】后台转码具体执行哪些步骤？

**可以直接说：**

消费者取到文件任务，读取 Redis 上传状态，把分片目录复制到正式处理目录，清理原临时目录和上传元数据，再合并完整文件。然后 ffprobe 读取时长与编码，必要时处理 HEVC，再生成 TS 和 m3u8。发生异常则标记文件失败；最后查询同稿件的失败数和未完成数，决定稿件转码失败或进入待审核。

**边界：** 当前会较早删除原上传状态和文件，因此不要说任意失败都能从原分片自动重试。

**源码：** [transferVideoFile](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoPostServiceImpl.java:259)。

### Q22 FFmpeg 命令怎么解释？

当前命令的主要参数是：

```text
ffmpeg -y -i 输入
  -c:v libx264 -preset fast -crf 23
  -c:a aac
  -f segment -segment_list_type m3u8
  -segment_list index.m3u8 -segment_time 10 输出格式.ts
```

libx264 编码 H.264 视频，aac 编码音频；preset 影响编码速度与压缩效率，crf 表达质量控制。segment 复用器切出媒体片段，m3u8 记录片段与时长。

**代码细节：** 当前格式字符串是 `%4d.ts`，不是 `%04d.ts`；前者不足宽度可能空格补齐，不能把零补齐写成已实现。`-y` 是允许覆盖输出，不是自动实现任务幂等或失败恢复。

**源码：** [FFmpegUtils](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/utils/FFmpegUtils.java:59)。

### Q23【P0】为什么使用 HLS？MP4 就不能边下载边播吗？

**可以直接说：**

HLS 用播放列表组织媒体片段，播放器按播放位置请求，适合 HTTP 分发和分段缓存，也为以后多码率组织提供基础。但 MP4 可以通过适当封装、渐进式下载和 Range 等方式播放，并不是必须全部下载完才能看。选择 HLS 不能靠贬低所有 MP4 播放方式来解释。

**当前边界：** 项目没有实现完整多档码率自适应，也没有证据说明已经部署 CDN。设置缓存头不等于已经接入 CDN。

### Q24 segment_time=10 意味着每片精确十秒吗？

**可以直接说：**

不是保证精确值。分段通常受关键帧位置等约束，指定十秒是目标，实际片长还要看输出与编码条件。若要更准确对齐，需要规划关键帧等参数，不能把所有片长都硬编码成十秒。

当前读取已有标准 m3u8 会保留注释；对非标准旧清单有补固定时长的兼容逻辑，这不能作为每个视频真实片长都相同的证据。机制可查 [FFmpeg 官方复用器文档源码](https://github.com/FFmpeg/FFmpeg/blob/master/doc/muxers.texi)。

### Q25 为什么单独判断 H.265？有没有重复编码？

**可以直接说：**

H.265 和 H.264 是编码，MP4 是容器，名字相近也不是同一层概念。当前检测 HEVC 后先转 H.264，之后切片命令仍使用 libx264，因此这条路径可能又编码一次。可以讲目前做了兼容处理，但不能说这已经是最省 CPU 的处理方案。

**改进思路：** 根据输入与目标兼容性规划一次完成编码和分段，或在可行时复用已兼容流；需要实际验证，不能只改成 copy 就保证所有输入可播。

### Q26 Java 如何调用 FFmpeg？为什么读标准输出和错误输出？

ProcessUtils 在非 Windows 下通过 shell 启动外部进程，分别开线程读取 stdout 和 stderr，再 waitFor 等待。持续读取是为了避免进程输出管道填满导致阻塞。

**重要边界：** 当前 waitFor 没有超时控制，返回后也没有严格检查非零退出码；读取线程没有完整 join 收尾，输出还会累积到内存。因此进程结束不等于转码成功。改进可以使用参数列表的 ProcessBuilder、超时和终止策略、退出码及产物验证、限长日志；这些不能描述成已经实现。

**源码：** [ProcessUtils](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/utils/ProcessUtils.java)。

### Q27【P0】状态机怎么设计？为什么不能转码成功就发布？

**可以直接说：**

文件有转码中、成功、失败三个状态；稿件有转码中、转码失败、待审核、审核成功和审核不通过。一个稿件可以有多个文件，某个失败就不能说整个稿件可用，全部完成后才进入待审核。审核通过才同步正式视频和文件记录，避免用户看到未完成或未审核内容。

**并发边界：** 当前消费者较简单，不等于每个状态迁移都已有版本 CAS 和重复任务保护。后台重复或跨实例并发处理仍需单独设计。

### Q28 播放器怎样拿到文件？

后端按 fileId 查正式视频文件记录，找到 m3u8，重写片段相对路径为带 fileId 的资源路径返回；播放器再请求对应 TS。接口设置 MIME 和缓存头，Java 当前通过普通文件流读出，并不是播放传输也用了 FileChannel.transferTo。

**别过度承诺：** 资源路径统一便于增加权限等措施，但当前资源接口本身不能据此认定已经有完整签名鉴权和防盗链。

**源码：** [播放列表读取](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/FileController.java:249)、[TS 读取](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/FileController.java:288)。

## 五 播放事件与聚合计数

### 图三 一次播放事件怎样产生多个结果

```mermaid
flowchart TB
    A[请求播放列表] --> B[构造播放事件并 LPUSH]
    B --> C[单播放消费者 RPOP]
    C --> D[Map 按 videoId 累加]
    D --> E[登录用户保存播放历史]
    E --> F[Redis 按日期累计播放]
    F --> G[尝试更新 ES 计数，失败记录日志]
    G --> H{不同视频数达阈值或队列取空}
    H -->|是| I[复制并清空 Map]
    I --> J[事务内逐视频增量 UPDATE]
    J -->|成功| K[等待后续事件]
    J -->|异常| L[批次合并回内存 Map]
    L --> K
    H -->|否| K
```

### Q29【P0】播放事件在哪里上报？请求线程完全不查数据库吗？

**可以直接说：**

返回播放列表时，后端根据正式文件记录构造 videoId、分 P 序号和可选 userId 的播放事件，写 Redis 队列。播放计数更新不在这条请求里同步完成，而由后台处理。但接口本身仍要查文件信息、读取播放列表，不能说整个播放接口零数据库访问。

**当前口径：** 触发点是播放列表请求，不是确认看满多少秒，也不是每个 TS 请求都加一次。资源缓存命中时可能绕过服务端，重复拉清单也可能多次上报，因此不等于精确有效观看次数。

### Q30【P0】Map 按视频聚合，具体怎么写？

```java
// 当前核心做法
private final Map<String, Integer> playCountMap = new HashMap<>();

void recordPlayback(VideoPlayInfoDto playback) {
    playCountMap.merge(playback.getVideoId(), 1, Integer::sum);
    // 后续还有历史、日统计与 ES 更新
}
```

同一个视频被消费一百次，Map 只保留一个 key、值变为一百。落库执行 `play_count = play_count + 100`，不是把每个事件都变成一条计数 UPDATE。

**可以口述：** 先把每次播放映射成 videoId 的增量，用 Map 合并相同视频，减少相同记录的重复更新。这个优化针对播放计数，不代表播放历史和 ES 等所有副作用都一并批量化。

**源码：** [recordPlayback](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/task/ExecuteQueueTask.java:148)。

### Q31【P0】什么时候刷库？500 是五百次播放吗？

**可以直接说：**

当前在 Map.size 达到 500 时刷库，size 是不同 videoId 的数量，不是事件数量。另一种触发是从 Redis 队列取到空，先刷 Map，再休眠。不能说每五百次播放必然刷一次，也不能说已经有固定每秒刷库的定时器。

**例子：** 视频 A 被看两千次，视频 B 被看三次，Map 大小还是二；如果队列持续不空，这两个 key 不足以触发五百个视频阈值。

### Q32【P0】批量更新 MySQL，是不是只执行一条 SQL？

**可以直接说：**

不是。updatePlayCount 方法接收聚合后的 Map，开一个数据库事务，在循环里每个视频执行一条增量 UPDATE。同一视频一百次播放可合成一次更新，但一百个不同视频仍是大约一百次更新。当前不是 CASE WHEN 一条 SQL，也不是已经用 MyBatis ExecutorType.BATCH 执行批处理。

```java
// 根据当前 Service 压缩的示意
@Transactional(rollbackFor = Exception.class)
public void updatePlayCount(Map<String, Integer> batch) {
    if (batch == null || batch.isEmpty()) return;
    for (Map.Entry<String, Integer> entry : batch.entrySet()) {
        if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
        videoInfoMapper.updateCountInfo(entry.getKey(), PLAY_COUNT_FIELD, entry.getValue());
    }
}
```

**源码：** [VideoInfoServiceImpl.updatePlayCount](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoServiceImpl.java:330)。

### Q33 HashMap 会不会线程不安全？

**可以直接说：**

当前 playCountMap 由一个播放消费循环访问，转码循环不修改它，刷库也是在同一播放线程内顺序执行，所以现有使用方式不需要仅因为线程池有两线程就换 ConcurrentHashMap。如果以后增加多个播放消费者共享同一 Map，就必须重新设计同步、快照和清空流程。

**追问：** 即使用 ConcurrentHashMap，也不自动让“复制、清空、刷库、失败回填”这一串动作整体原子。

### Q34 刷库失败了，具体怎么处理？

当前先复制批次，再清空累计 Map，调用事务服务；抛异常时把批次增量合回 Map。

```java
// flushPlayCount 的核心逻辑
Map<String, Integer> batch = new HashMap<>(playCountMap);
playCountMap.clear();
try {
    videoInfoService.updatePlayCount(batch);
} catch (Exception ex) {
    batch.forEach((videoId, delta) -> playCountMap.merge(videoId, delta, Integer::sum));
}
```

**可以口述：** 普通执行失败通过事务回滚后把内存增量放回，后续继续尝试，不是直接丢掉。但回填只在当前进程里，仍然不是持久重试任务。

**源码：** [flushPlayCount](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/task/ExecuteQueueTask.java:110)。

### Q35【P0】会丢数据或重复计数吗？

**可以直接说：**

会有风险。Redis RPOP 后事件已经离队，进程在落库前崩溃，内存增量可能丢失；如果数据库已经提交但客户端收到提交异常，应用按失败再次加回重试，也可能重复加。重复播放请求本身也没有完整的事件去重标识，所以不能声称这套实现恰好一次。

**改进方向：** 持久待处理记录或带 ACK 的队列、消费幂等或批次去重、明确重试与对账。引入 MQ 也需要这些设计，不能只换中间件名字就保证准确。

### Q36 同一播放事件还有哪些副作用？都在一个事务吗？

recordPlayback 当前依次做 Map 累加、登录用户历史记录、Redis 每日播放计数、ES 播放计数。只有最终聚合计数写入由对应数据库事务控制，其他步骤没有一个跨 MySQL、Redis、ES 的原子事务。

ES 更新单独 catch，异常不阻断已执行的历史与后续可刷库计数；但如果更前面的历史操作异常，后面的日统计和 ES 可能没有执行。不能说所有错误都被完全隔离、三个计数永远一致。

**可以口述：** 同一消费者统一处理同一事件，避免事件被两个消费者抢走后各做一半职责，但这与跨存储事务一致性仍是两回事。

### Q37 高流量下一直不空，会不会一直不刷库？

**可以直接说：**

当前确实存在这个边界。如果同一热门视频持续来事件，不同视频数量一直很少，队列又持续非空，就可能长期只累计不落库。合理的改进是同时设置最大等待时间或累计事件数，形成“视频数、事件数、时间任一达到就刷新”的受控策略，但当前代码没有完整实现这些触发。

### Q38【P0】项目里有没有一个适合讲的排查例子？

**已有记录中的例子：** 播放资源能返回，但历史等副作用没有按预期更新。旧结构曾把同一队列拆给多个消费者做不同事情，还存在两线程池中第三个长期循环无法运行的问题。当前代码统一成一个播放消费者处理同一事件的历史、日统计、ES 与聚合计数，转码独立一个消费者。

**讲述顺序：** 先说资源播放正常但历史为空的现象，再讲队列消费位置和长期线程占用，最后讲职责统一和回归测试。该排查来自已有报告和代码，只有自己确实参与过，才用第一人称说“我定位并修复”。

**原记录：** [运行日志巡检与修复](/Users/ahs/easylive-java/运行日志巡检与修复-2026-10-21.md:52)。

### Q39 播放量、在线人数、UV 是同一个统计吗？

**可以直接说：**

不是。当前播放量按队列事件累加，在线人数按短期设备心跳近似维护，UV 通常需要按统计窗口去重用户或设备。一个人重复播放会产生多个播放事件，同一个用户多设备也可能对应多个在线标识，不能混成精确独立用户数。

每日播放计数使用按日期的视频 key，后台统计再汇总到作者维度；它与总播放量和在线人数的存储周期也不同。

### Q40 这些统计逻辑有测试吗？

**可以直接说：**

当前有 PlaybackRegressionTest，验证同一播放事件会更新登录用户历史、每日计数和聚合计数，也验证 ES 失败不阻断历史及批次计数。这里使用 Mockito 替身和反射调用，没有启动真实 MySQL、Redis 或 ES。

**边界：** 有测试源码不等于本次已经运行通过；mock 的正常调用也不能证明宕机恢复、提交不确定性和真实高并发没有问题。

**源码：** [PlaybackRegressionTest](/Users/ahs/easylive-java/easylive-web/src/test/java/com/easylive/web/task/PlaybackRegressionTest.java)。

## 六 设备心跳与在线人数

### 图四 在线状态如何过期

```mermaid
flowchart TB
    A[页面提交 fileId 与 deviceId] --> B{设备心跳键是否存在}
    B -->|不存在| C[写入短期心跳键，在线数加一]
    B -->|存在| D[刷新设备和计数键有效期]
    C --> E[继续心跳则保持在线]
    D --> E
    E -->|停止心跳| F[设备键过期]
    F --> G[过期事件监听器收到通知]
    G --> H[解析 fileId，在线数减一]
```

### Q41【P0】在线人数具体怎么实现？

**可以直接说：**

客户端上报 fileId 和 deviceId，后端按这对信息生成设备心跳键。首次发现设备键不存在时，写入短期状态并增加该文件的在线计数；已存在时刷新过期时间。设备不再心跳，键过期后监听器根据 key 中的 fileId 减少在线计数。

这是近似状态展示，不是结算或精确审计口径。

**源码：** [reportVideoPlayOnline](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/RedisComponent.java:165)、[RedisKeyExpirationListener](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/component/RedisKeyExpirationListener.java)。

### Q42 TTL 是八秒还是八千秒？单位看哪里？

**可以直接说：**

要看实际调用的时间单位。常量虽然名字带 SECONDS，但值为 1000，RedisUtils.setex 和 expire 实际用 TimeUnit.MILLISECONDS，所以设备键设置的是约八秒，在线计数相关 TTL 约十秒。注释里写“秒”不能替代代码里的单位。

**代码入口：** [RedisUtils.setex](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/redis/RedisUtils.java:69)。

### Q43 过期通知一定实时、一定能收到吗？

**可以直接说：**

不保证。要启用相应 keyspace 通知，过期事件的产生和处理也可能有延迟。通知基于 Pub/Sub，订阅断开时错过的消息不会自动补发。因此在线数可能暂时偏差，不能当成准确人数。

参考 [Redis 官方过期通知说明](https://redis.io/docs/latest/develop/pubsub/keyspace-notifications/)。TTL 过期的是键，不是可靠投递的离线消息。

### Q44 两个心跳同时来，会不会重复加人数？

**可以直接说：**

当前是先 hasKey，再 SET，再 INCR，整体不是一个原子操作。两个请求都看到键不存在，可能各加一次。单条 INCR 原子，不代表前面的判断与写键也原子。

**改进思路：** 用 Lua 将存在性检查、设备登记和加计数合在一起，或者换成按设备记录最后心跳时间的 ZSet。不能说现有代码已经使用了 Lua 解决此竞争。

### Q45 多实例都监听过期事件，会怎样？

**可以直接说：**

Pub/Sub 不是竞争消费者组。如果多个实例都收到同一个过期事件，又都去减少同一在线计数，就可能重复扣减。当前监听器没有消费去重和跨实例唯一执行机制，所以不能把它描述成天然分布式精确计数。

**进一步说明：** Redis 共享存储解决可见性，不能自动解决每个订阅者都执行一次的业务语义。

### Q46 如果重新设计，你会怎么更稳地统计在线？

**通用改进答案：**

可以一个 fileId 对应一个 ZSet，member 是设备标识，score 是最后心跳或到期时间。心跳时更新本设备，再清理过期成员，最后 ZCARD 统计有效设备。清理与统计如果需要同一时点，可放 Lua 原子执行，并对热点 key、清理量和频率做边界控制。

**明确：** 这是改进方案，当前项目是设备 String 键加计数与过期监听，不是已经实现 ZSet 在线人数。

## 七 ES 多字段搜索与热搜榜

### 图五 搜索与热榜各做什么

```mermaid
flowchart LR
    A[用户提交关键词] --> B[Redis ZSet 对关键词加一]
    A --> C[ES multiMatch 标题和标签]
    C --> D[排序、分页、标题高亮]
    D --> E[批量查询作者信息并组装结果]
    B --> F[按分数倒序取前十热词]
```

### Q47【P0】ES 搜哪些字段？用了 IK、向量或 RRF 吗？

**可以直接说：**

当前搜索 videoName 和 tags，使用 multiMatchQuery。索引创建代码里标题采用 standard 分词，标签用逗号 pattern 分词，没有看到本链路使用 IK、向量检索或 RRF。它是关键词搜索项目，不要把商城的检索技术直接写进来。

**源码：** [EsSearchComponent](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/EsSearchComponent.java:231)。中文分词效果如果需要改善，可以评估调整索引分析器，但属于后续工作。

### Q48 高亮、排序、分页代码怎么写？

```java
// 关键调用节选并压缩
builder.query(QueryBuilders.multiMatchQuery(keyword, "videoName", "tags"));
builder.highlighter(new HighlightBuilder()
    .field("videoName")
    .preTags("<span class=\"highlight\">")
    .postTags("</span>"));
if (orderType != null) builder.sort(allowedOrderField, SortOrder.DESC);
builder.sort("_score", SortOrder.DESC);
builder.from((pageNum - 1) * pageSize).size(pageSize);
```

返回时读取 hit 的高亮片段替换显示标题。排序类型来自后端枚举，不随意接受用户提供的字段表达式。多个字段排序有先后关系，不能说选了播放量排序以后仍永远以相关性为第一优先级。

### Q49 深分页为什么会慢？你项目怎么处理？

**可以直接说：**

当前用 from/size，页数很深时检索端要处理更多前置结果，成本增加，也受到结果窗口限制。项目没有在这条入口实现 search_after 加 PIT 等深翻页方案，所以不能说已经解决百万页翻页。可以限制最大页深，必要时再设计稳定排序与游标式翻页。

### Q50【P0】Redis ZSet 热搜具体怎么做？

**可以直接说：**

以关键词作为 member，搜索次数作为 score。每次请求通过 incrementScore 加一，取热搜时 reverseRange 按分数倒序取前十，接口传入 top 后转换成零开始的末尾下标 top-1。

```java
redisTemplate.opsForZSet().incrementScore(key, keyword, 1);
Set<String> top = redisTemplate.opsForZSet().reverseRange(key, 0, 9);
```

**源码：** [RedisUtils 的 ZSet 操作](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/redis/RedisUtils.java:196)。当前用的是搜索请求次数，不是去重用户数。

### Q51 这是今日热榜吗？刷请求会不会影响？

**可以直接说：**

当前使用一个固定 ZSet key，没有在这条计数路径中按日期分桶、设置时间窗口或热度衰减，所以更接近累计榜，不能说是严格今日热榜。重复请求和机器人刷搜索也可能增加分数，词的归一化、异常流量过滤与时间窗口都是可以补充的改进。

### Q52【P0】ES 和 MySQL 一致性如何保证？像商城用 Outbox 吗？

**可以直接说：**

当前审核通过后尝试写 ES，某些异常仅记录日志以免阻断审核，计数也有直接调用 ES 更新的路径，没有商城那套商品 Outbox、租约和外部版本恢复机制。因此存在数据库已经成功、索引未更新的窗口，也可能出现缺文档导致后续计数更新失败。

**更细的边界：** saveDoc 发现文档已存在时不会执行完整内容更新，虽然类里有私有 updateDoc 方法，也不能据此说重新审核后标题标签一定同步。要保证一致性，需要明确增量更新、重建、持久重试等机制；不要把这些说成当前已实现。

### Q53 搜索结果为什么再查 MySQL？与商城复核一样吗？

**可以直接说：**

当前这条搜索结果回库主要是收集作者 userId，批量查询作者资料，再用 Map 补昵称。它不是商城那样对商品价格、库存和可售状态逐项复核。空作者列表时跳过查询，避免无条件读全表；组装时按 userId 对应，不能靠两个列表下标配对。

## 八 投币与互动事务

### 图六 条件更新保护余额

```mermaid
flowchart TB
    A[用户投币请求] --> Z[Controller 鉴权并取得用户]
    Z --> B
    subgraph TX[saveAction 的 MySQL 本地事务]
    B[检查视频和动作类型] --> C[查询是否已投币，禁止给自己投币]
    C --> E[条件 UPDATE 扣付款方余额]
    E -->|影响零行| F[余额不足等失败，抛异常回滚]
    E -->|成功| G[给作者加币]
    G --> H[写动作记录，更新视频硬币数]
    end
    H --> I[全部成功后提交事务]
```

### Q54【P0】投币后端具体怎么实现？

**可以直接说：**

Controller 登录校验后取得当前用户，调用有事务的 saveAction。服务方法内检查视频存在、动作类型有效、是否给自己投币以及是否有已有投币动作，再扣用户硬币、给作者加币、插入动作记录并增加视频硬币计数。数据库检查与写入由这个本地事务包住，失败抛异常回滚。

**源码：** [UserActionServiceImpl.saveAction](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/UserActionServiceImpl.java:180)。

### Q55【P0】两个请求同时扣币，怎么防余额变负？

不是 Java 先读余额再拿旧值覆盖，而是在数据库更新表达式中检查更新后余额：

```sql
UPDATE user_info
SET current_coin_count = current_coin_count + :changeCount
WHERE user_id = :userId
  AND current_coin_count + :changeCount >= 0;
```

扣币传入负增量。竞争更新同一行时由数据库协调，语句只有条件成立才修改，Java 检查影响行数，零行就拒绝。加币为正时，当前 XML 还会增加累计硬币字段。

**源码：** [UserInfoMapper.changeCoin](/Users/ahs/easylive-java/easylive-common/src/main/resources/mapper/UserInfoMapper.xml:799)。这保护余额下界，不代表业务动作从此不会重复执行。

### Q56 扣款成功、作者加币失败，会自动回滚吗？

**可以直接说：**

saveAction 使用 `@Transactional(rollbackFor = Exception.class)`，数据库扣币、加币和动作记录在同一本地事务中，失败抛出的 BusinessException 是 RuntimeException，应该向事务边界传播以回滚。不能在内部只记日志就正常返回，还期望自动撤销扣款。

**范围：** 本地事务只管理参与的数据库操作，不会自动撤销 Redis 和 ES 的远程副作用。

### Q57【P0】查询没有投币记录，再插入，就不会重复投币了吗？

**可以直接说：**

先查询只能拦住已存在记录，两个并发请求仍可能同时查不到。当前代码有这层检查，但本次没有可核对的建表脚本证明数据库对投币业务范围有正确唯一约束，也没有完整请求幂等摘要链路，所以不能承诺已经覆盖并发重复投币。

**设计方向：** 明确唯一业务范围并建立数据库约束，动作标识或幂等键用于识别重放，冲突时回滚再按业务语义处理；如果还允许部分重复动作，约束需按动作类型设计，不能随便给所有互动共用一条错误规则。

### Q58 数量有 @Min、@Max 就绝对合法吗？

**可以直接说：**

Controller 的 actionCount 有一到二的范围限制，但没有 @NotNull，空值会被当前逻辑改成零。范围注解一般不把 null 当作越界，所以投币分支还应按业务明确要求有效数量，Service 也不能只依赖浏览器输入。当前不能说所有非法或缺失参数都已完整拦截。

### Q59 点赞、收藏是幂等接口吗？

**可以直接说：**

当前是切换语义：查不到动作就新增并加计数，查到就删除并减计数。因此同一个请求重发两次，可能从点赞变回未点赞，不能把它叫成“重复提交结果不变”的幂等接口。要改成幂等，可以把目标状态明确为点赞或取消点赞，再按唯一动作记录和条件变更处理。

**额外风险：** 集合计数还直接更新 ES，数据库回滚不会自动回滚 ES。不能把存在事务注解等同于所有外部系统一起成功。

## 九 弹幕 登录与验证

### Q60 弹幕后端保存什么？怎么和播放进度对应？

**可以直接说：**

弹幕保存 videoId、fileId、内容、颜色、模式、播放时间点、发送用户与时间。发送时检查视频和弹幕开关；加载时按 fileId 查询记录，前端结合播放器当前进度展示。播放时间点与发送的墙上时间不同，不能拿用户几点发送来决定视频第几秒出现。

**源码：** [VideoDanmuController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/VideoDanmuController.java:48)。当前查询还需要注意结果规模、排序和字段归属等边界。

### Q61 实时弹幕是不是 WebSocket 推送？

**可以直接说：**

当前核对的链路是 HTTP 发送和加载，前端按视频进度渲染，没有看到本项目这条路径使用 WebSocket 服务端广播。点播弹幕随媒体时间显示，不等于聊天室那种实时推送。不要因为简历写“弹幕交互”就自称实现了 Netty 或 WebSocket 房间系统。

### Q62 登录态怎么做？用了 JWT 和 Spring Security 吗？

**可以直接说：**

EasyLive 当前通过随机 token 对应 Redis 用户信息，接口使用自定义注解与 AOP 在进入业务前检查请求头 token 和 Redis 登录态；当前核对的这条链路不是商城的 JWT 与 Spring Security。登出删除对应 token，可以撤销该服务端会话。

**不要过度说法：** JWT 也能结合服务端状态撤销，Session 也能外置共享，不能说它们原理上完全做不到。这里只说明本项目做出的选择。

**源码：** [GlobalOperactionAspect](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/aspect/GlobalOperactionAspect.java)、[RedisComponent 登录态](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/RedisComponent.java:49)。

### Q63【P0】面试官问“项目遇到什么问题”，怎么组织？

不要只说“发现 bug 让 AI 改”。按以下结构选择真实参与过的一件事：

```text
现象：用户做了什么，出现什么错误结果
定位：沿接口、队列、消费者、SQL 或进程找到哪一步
修改：具体改了哪个判断、职责或查询
验证：相同操作复测，补一个异常或正常对照
边界：本次还没有验证哪些情况
```

可准备的题材：播放成功但历史没有更新；无活动时日统计空集合导致错误查询；审核重复奖励；FFmpeg 阻塞或输出失败；搜索缺索引文档。这些仅是有源码或记录可对照的题材，不自动成为你的亲身经历。

### Q64 你怎么测试？有真实性能数据吗？

**可以直接说：**

项目有 mock 回归测试和历史接口联调记录，验证内容要分开讲。Mockito 验证的是调用和规则分支，Mapper SQL 生成测试不是实际 MySQL 执行；接口返回成功也不能证明转码产物、统计准确率和宕机恢复都正确。

本次没有重测真实上传、FFmpeg 或并发能力，不能把旧笔记和源码注释里的合并数字作为已复现基线。若要补性能，应固定文件、大小、分片、磁盘和环境，重复测量并验证合并哈希与最终可播产物。

### Q65 用 AI 辅助开发，怎么解释个人贡献？

**可以直接说：**

AI 参与分析和代码实现，我自己负责过的需求、排查、修改和验证按实际说清楚。我会结合一条链路解释输入、状态变化和异常处理，比如为什么播放聚合仍可能丢增量、为什么余额条件更新不等于完整幂等。能理解并验证的范围明确说明，暂时没核对的实现不猜。

“我理解原理”“我亲自写过”“我借助 AI 完成”不是同一件事，不需要临场编一个手写比例。

### Q66 如果继续完善，你最先改哪几处？

**可以直接说：**

先补关键正确性：上传的边界、重复片与合并完整性，FFmpeg 的超时、退出码和产物校验；然后补异步可靠性，解决数据库与队列双写、取走即丢和任务恢复；统计增加最大等待与幂等恢复，在线人数改成可清理的设备集合；最后再完善搜索同步与扩容。

不是第一步就上很多中间件。先明确问题、可接受的误差和可靠性要求，再选择任务表、ACK 队列或 MQ 等实现。

## 十 面试前优先练这十五组

| 顺序 | 对应问题 | 必须会说的关键点 |
| --- | --- | --- |
| 1 | Q01、Q04 | 上传到可播放、播放事件到计数两条主线 |
| 2 | Q06—Q10 | 5MB 顺序上传，用户和上传标识，Redis 与本地文件各管什么 |
| 3 | Q11—Q14 | 当前分片校验和续传能力的边界 |
| 4 | Q15—Q16 | transferTo 循环、返回值、完整性和性能证据 |
| 5 | Q17—Q20 | 后台消费者、两个长期循环、Redis List 不带可靠 ACK |
| 6 | Q21—Q22 | 合并、探测、编码、切片的实际执行顺序 |
| 7 | Q23—Q28 | m3u8 与 TS、关键帧、外部进程和审核状态 |
| 8 | Q29—Q32 | 触发口径、Map 聚合、500 是视频数、不是一条 SQL |
| 9 | Q33—Q37 | 单消费者访问、失败回填、宕机丢失与刷库延迟 |
| 10 | Q38—Q40 | 真实问题叙述、统计口径和测试证据 |
| 11 | Q41—Q46 | 心跳 TTL、非原子首次登记、过期通知和多实例误差 |
| 12 | Q47—Q51 | 关键词字段、高亮、分页、ZSet 累计热榜 |
| 13 | Q52—Q53 | ES 同步缺口、作者信息补齐与商城复核的区别 |
| 14 | Q54—Q59 | 余额条件更新、影响行数、事务与幂等不是一回事 |
| 15 | Q60—Q66 | 点播弹幕、Redis token、真实经历与改进顺序 |

## 十一 简历表述建议

这是根据当前源码可核对能力收窄后的参考，不自动替换你的简历：

> 实现视频分片上传与临时进度管理，使用 FileChannel.transferTo 按序合并文件，后台消费 Redis 任务并调用 FFmpeg 编码，生成 m3u8 与 TS 供点播使用。
>
> 使用 Redis List 缓冲播放事件，按 videoId 聚合增量，在事务中逐视频更新 MySQL；通过设备心跳、TTL 和过期通知维护近似在线人数。
>
> 基于 Elasticsearch 实现标题与标签多字段搜索及高亮，使用 Redis ZSet 累计搜索热词；投币通过余额条件更新与本地事务避免余额扣成负数。

如果后续真正补齐断点恢复、可靠任务与并发幂等，再按代码和验证结果升级表述。

## 十二 旧笔记中不要继续背的说法

| 不准确或过满的说法 | 建议怎么改 |
| --- | --- |
| 切片上传就已经完整断点续传 | 需要上传标识恢复、进度查询、跳过已传片与最终校验 |
| 任意大小视频都能上传 | 仍受业务大小、磁盘、超时、分片数和处理能力限制 |
| Redis 元数据共享就完成分布式上传 | 本地文件也要共享或路由，不能只共享状态 |
| transferTo 在任何平台都绝对零拷贝 | 可能利用优化传输路径，实际与系统、通道类型有关 |
| MP4 必须全部下载完才能播 | MP4 也可以渐进播放和 Range；HLS 提供分段组织能力 |
| 片长固定十秒、多码率已完成 | 十秒是目标，受关键帧影响；当前未实现完整自适应多码率 |
| 两线程池就有两个转码工作者 | 当前一条转码循环、一条播放循环 |
| Redis 队列一定不丢 | RPOP 后没有 ACK 和持久处理中状态，仍有丢失窗口 |
| 五百个播放事件后刷一条 SQL | 阈值是不同视频数，聚合后每个视频一条 UPDATE |
| failed 回填 Map 就不会丢或重复 | 进程崩溃会丢内存；提交结果不确定时还可能重复 |
| 在线人数精确、天然多实例安全 | 当前近似计数，存在登记竞争、通知丢失和重复订阅问题 |
| 搜索用了 IK、RRF、向量 | 本项目当前链路用 standard、标签 pattern 和 multiMatch |
| 缓存配置有 key 就一定是今天热榜 | 当前热搜没有按日期和窗口自动分开 |
| 有事务就有完整投币幂等 | 余额条件保护、事务原子性与重复请求唯一约束要分别解决 |
| Redis 快因为不会写磁盘 | Redis 可以配置持久化，不能把不落盘作为通用结论 |
| JWT 完全无法撤销，Session 无法共享 | 两者都可以配合服务端设计，不能用绝对化说法 |

## 十三 源码与证据导航

| 主题 | 文件 |
| --- | --- |
| 后端版本和模块 | [根 pom.xml](/Users/ahs/easylive-java/pom.xml) |
| 用户端上传和播放资源 | [FileController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/FileController.java) |
| Redis 上传状态、队列、在线和热榜 | [RedisComponent](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/RedisComponent.java) |
| Redis 操作、单位与异常返回 | [RedisUtils](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/redis/RedisUtils.java) |
| 前端实际上传方式 | [UploadPublish.vue](/Users/ahs/vue3/easylive-frontend/src/views/UploadPublish.vue) |
| 提交、转码、合并与状态 | [VideoInfoPostServiceImpl](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoPostServiceImpl.java) |
| FFmpeg 与 ffprobe 参数 | [FFmpegUtils](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/utils/FFmpegUtils.java) |
| 外部进程处理 | [ProcessUtils](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/utils/ProcessUtils.java) |
| 稿件状态 | [VideoStatusEnum](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/entity/enums/VideoStatusEnum.java) |
| 文件转码状态 | [VideoFileTransferResultEnum](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/entity/enums/VideoFileTransferResultEnum.java) |
| 转码与播放消费者 | [ExecuteQueueTask](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/task/ExecuteQueueTask.java) |
| 播放聚合落库和审核 | [VideoInfoServiceImpl](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/VideoInfoServiceImpl.java) |
| 计数字段白名单 SQL | [VideoInfoMapper.xml](/Users/ahs/easylive-java/easylive-common/src/main/resources/mapper/VideoInfoMapper.xml:812) |
| 每日统计 | [StatisticsInfoServiceImpl](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/StatisticsInfoServiceImpl.java) |
| 过期监听 | [RedisKeyExpirationListener](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/component/RedisKeyExpirationListener.java) |
| ES 查询和更新 | [EsSearchComponent](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/component/EsSearchComponent.java) |
| 搜索与心跳 API | [VideoController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/VideoController.java) |
| 投币与点赞等动作 | [UserActionServiceImpl](/Users/ahs/easylive-java/easylive-common/src/main/java/com/easylive/service/impl/UserActionServiceImpl.java) |
| 扣币条件 SQL | [UserInfoMapper.xml](/Users/ahs/easylive-java/easylive-common/src/main/resources/mapper/UserInfoMapper.xml:799) |
| 动作入参 | [UserActionController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/UserActionController.java) |
| 点播弹幕 API | [VideoDanmuController](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/controller/VideoDanmuController.java) |
| 登录 AOP | [GlobalOperactionAspect](/Users/ahs/easylive-java/easylive-web/src/main/java/com/easylive/web/aspect/GlobalOperactionAspect.java) |
| 播放消费者 mock 测试 | [PlaybackRegressionTest](/Users/ahs/easylive-java/easylive-web/src/test/java/com/easylive/web/task/PlaybackRegressionTest.java) |
| 统计与其他回归测试 | [RuntimeRegressionTest](/Users/ahs/easylive-java/easylive-common/src/test/java/com/easylive/regression/RuntimeRegressionTest.java) |
| 既有排查记录 | [运行日志巡检与修复](/Users/ahs/easylive-java/运行日志巡检与修复-2026-10-21.md) |
| 本次对照的简历 | [业务技术强化版简历](/Users/ahs/Documents/毕设/docs/10-求职材料/简历-代齐润-Java后端-业务技术强化版-20261105.docx) |

本文图表为 Mermaid，支持 Mermaid 的 Markdown 预览器可以渲染。本文只检查图块、链接和题号结构，没有做图像渲染验收。
