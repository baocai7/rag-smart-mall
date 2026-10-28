# B05 明确确认的旧商品索引代删除（2026-10-28，HTTP/执行与相关回归已验证）

一项任务只对应当前namespace内一个已知重建任务目标与一个确切index UUID。需要规范UUID requestId、sourceJobId、physicalIndex、indexUuid、candidateFingerprint与confirmation=DELETE_INDEX；不支持通配、任意namespace、批量隐式扩展或把预览当删除授权。新执行开关smart-mall.search.product-cleanup.enabled默认false，扫描/初延迟默认5s/10s、心跳5s、任务上限1m；每轮最多一项。关闭执行仍可查历史、取消未登记尝试的任务以及重放已受理请求，但不接受新删除/重新授权。

POST /api/v1/admin/catalog/index-cleanups返回202；GET同资源keyset页默认10/最大20、GET /{taskId}详情；POST /{taskId}/cancel唯一confirmed=true；POST /{taskId}/resume唯一physicalIndex/indexUuid/candidateFingerprint/confirmation=DELETE_INDEX四字段。六字段受理JSON闭合，重复/尾随/未知/缺失/非规范ID和额外query均拒绝，JSON/no-store，唯一OpenAPI schema。JWT维护权限与每次当前DB ACTIVE平台管理员共同检查；维护grant不替代角色。

受理在ES事务外取得新预览，核对精确对象和指纹；SQL namespace锁、二次幂等查询、源任务锁/快照重检、intent插入与请求审计同事务。同actor/UUID同内容重放，改变确认对象/指纹409；同namespace/代/UUID只保留一个任务，避免换UUID重复创建。原始requestedBy/requestHash保持，重新授权记录当前authorizedBy及审计，并更新本次确认指纹。取消或REVIEW_REQUIRED的同一旧对象可在重新变为eligible后用独立resume明确重批；重新批复不抹掉累计登记数。

状态PENDING→DELETING→COMPLETED。任务持有60s owner/token/authorizedBy租约与独立心跳，过期可重领，旧token不能提交；ES操作不持SQL事务。每次真正调用删除端口前，当前权限/路由/活动发布/源任务/资格再次确认，持久登记一次尝试和审计同事务。reservedDeleteAttempts表示已登记许可，进程在登记后、发出请求前丢失也不退还，因此不是实际HTTP DELETE计数。每次人工批准最多3次登记，累计数保留，达到上限转REVIEW_REQUIRED。

只允许成熟终态、无alias且不受当前/配置/上一发布来源/在建或未决发布保护的已知对象。执行按当前资格重新核对，不要求队列等待期间route永不前进；如果仍eligible且同一UUID，可以继续。删除端口再查UUID、任何alias和实际读代，使用唯一派生物理名，ACK后再观察缺失。新UUID/新alias绝不被旧任务当作授权；不会删除业务商品、任务历史或审计。

完成outcome区分DELETE_CONFIRMED与ABSENT_CONFIRMED。删除异常/超时或SQL确认失败保留DELETING并30s延期，既不误报完成也不把未知结果标为确定失败。重领发现目标已缺失可在原授权人被撤权后写入缺失确认；这是历史动作对账，不是授予新删除许可。新权限丢失/对象变化/保护变化或尝试上限进入REVIEW_REQUIRED。首次登记之前可取消且自然重放一次审计；任何登记之后取消409，不能撤回已批准的在途动作。撤权阻止新的许可，不能原子撤回已进入网络的旧调用。

V20只新增ops_product_index_cleanup及队列/历史/幂等/对象唯一索引、源任务和两授权人FK、状态/次数/完成结果与时间CHECK，不改V1-V19或业务数据。原始对象与任务审计保留，回滚停用执行并保留表/意图；实际索引删除不可由数据库回滚恢复。小型隔离MySQL8测试不证明生产DDL元数据锁或容量零影响，既有库未迁移。

已通过34定向单测（其中新增删除23，旧预览11），首轮14IT中13通过/1数字类型夹具断言失败：重新授权后实际任务已完成，JDBC小整数返回Integer而非Long，改为Number.longValue后补跑该场景及HTTP2IT通过。此前新IT Container通配导入冲突与HTTP helper复合var声明均为编译0执行，已修正。V20空库/旧库升级、80业务表和重复校验通过；最终回归再加入NULL完成结果/终态时间的真实CHECK拒绝断言。

内部执行使用真实MySQL/ES，目标仅随机rebuild-exec-命名空间的v2，除UUID替换故障外由生产执行器操作；身份/旧终态历史/读alias、显式poll、租约/延期/SQL触发器为夹具。代理真实转发ES DELETE后丢响应；缺失恢复不再调用删除端口。另实际请求/尝试/完成审计拒写回滚、撤权重批、取消栅栏、登记后未发送的丢失恢复、UUID替换保护与三次上限有断言；服务重建不代表OS进程崩溃。

HTTP延续真实修复与预览链，新增32应用HTTP，无额外模型调用。生产自动调度完成两个精确任务（v2/v4），11条cleanup审计、3次累计登记/3次删除端口调用，其中一次因新alias受保护，最终两个索引被删除。端口和worker屏障控制竞态：首次登记前取消可拦住旧claim，登记后取消409；新alias导致复核后需明确重批；独立心跳实际推进。原修复53HTTP/8本机Embedding及预览19HTTP分别保存，不与删除32混算。预览文件中的保留事实发生在后来明确删除之前，不代表全流程结束时v2/v4仍存在。

明确剩余：REVIEW_REQUIRED遇到目标已缺失或UUID被替换时，当前resume要求重新eligible，不能仅以观察确认旧对象已不存在；下一步需要无新DELETE的人工核对终结入口。当前没有原子UUID CAS删除接口，SDK删除按名字，预读guard不能防御读后手工alias/同名重建ABA；不支持任意外部并发改索引、多实例/任意迟到请求的无限期保证。正式保留策略、UI/商品运营角色、真实数据/provider质量/容量及B05/G3/G4/P0仍待；测试删除只发生在授权隔离容器。

最终同一命令931应用单测/173类及58IT/13类全部通过，新增23unit/13内部IT、扩展既有HTTP1类；此前34定向、混合14与补跑2IT不累加。1298声明Java/SQL/build输入执行前后无漂移，32本轮源码与12份证据由独立校验器HASHES_MATCH绑定；继承的其他配置用例包含在总数中，不归本轮新写。
内部响应丢失实际DELETE HTTP观测1次，缺失恢复不重复调用。证据product-index-deletion-*20261028分别存32删除HTTP、13执行IT、19预览/53修复及旧回归、失败轮与汇总；保留事实按阶段解释。原始XML环境/日志正文、JWT/密码/签名URL不归档，YAML/seed仅归档时另记hash，不称执行前绑定。所有系统Gate仍NOT_EVALUATED。

2026-10-28后续阶段补记：上文人工核对待办已由 [product-index-reconciliation-contract.md](product-index-reconciliation-contract.md) 实现并验证；本文件931/58与旧保留事实属于原删除阶段，新的943/67及原UUID核对证据独立归档，不改写旧证据。
