# B21 已接通参数的读后/写后当前授权与快照一致性

2026-10-30，复核现有消费者时发现每日模型预算、Chat请求超时与AI入口三类已接通参数的管理read/publish只在开始查权限。此项不新增参数/路径/消费者，不触及仍待具体批准的Embedding超时补丁，不重新解释过去消费证据为全系统通过。

## 修正行为

三类管理read改为短READ_COMMITTED/5秒事务：查当前ACTIVE未删用户/ACTIVE管理员及config:manage，读取原ACTIVE与历史，随后再读同key的ACTIVE文档并复核同actor当前授权。ACTIVE文档改变409而不返回混合history；角色撤回403优先于版本冲突，不返回snapshot。依赖故障沿原503，不伪装默认/空成功。两次ACTIVE比较含完整受支持文档字段，不能把任意外部数据库篡改或历史行独立修改当作被完全防护。

publish原READ_COMMITTED/5秒事务在退役旧ACTIVE、插入新版本与审计写完后再复核当前同actor权限。写后另一连接已提交撤权则403，整个旧退役/新版本/审计回滚；最终授权查询故障503同样不得报成功。原角色判定与审计PLATFORM_ADMIN保持，原路由/请求严格字段/版本CAS/有限历史/成功no-store不变。

运行时current/check/capabilities的REQUIRES_NEW读取、部署默认、预算计数/UTC窗、Chat请求时限及AI入口行为未改。没有新设置键、任意配置查询、敏感value_cipher读取或附加连接池层；管理read用同一连接RC与乐观复核，不用嵌套授权事务占第二连接。

## 验证计划与限制

三份现有单测各加8例，共24新例，涵盖读后撤权/末次DB故障/actor变化/ACTIVE变化，写审计后撤权/末次DB故障/actor变化及正序。新增真实HTTP IT覆盖三种既有参数的真实history读后独立提交grant撤回、真实配置+审计写后独立撤回/全回滚，以及读history期间另一个HTTP提交新版本导致409/恢复一致。实际核对事务RC，数据库池满503与恢复，消费者最终值保持且模型计数未产生。

最终1483应用unit/203类与4相关IT/4类全过，完整范围见下；末次检查至commit/HTTP响应仍有窗口，不能保证任意晚到撤权永久原子；REQUIRED受外层事务隔离影响、外部修改、任意长历史/多实例/质量容量与系统Gate另验。管理read可能因并发发布409，客户端应刷新，不能据此重发publish。

## 最终固定输入与验证（2026-10-30）

同一命令1483应用unit/203类、4相关IT/4类通过，0失败/错误/跳过，01:51，于13:14:27结束。新增24unit=三类现有service各8，未新建unit类；新增1真实HTTP IT/34观察（含2登录），旧预算64/Chat34/入口61为三独立回归场景，共193应用HTTP，不是193个JUnit测试，也不与旧85IT、前端129/342相加。

新IT在真实history查询返回后由另一连接提交grant撤回，三种读取均403且无data；真实retire/新版本/audit写入已在事务内可见两版本/两审计后独立撤权，三种POST均403，完整SQL快照恢复至原1版本/1审计。读history期间另一实际HTTP成功发布新版本，原GET均409；恢复读effective/history均为v2，最终三键各2版本/2审计、总6/6。spy断言这些屏障处实际事务为READ_COMMITTED，非仅mock权限变化。

新IT还验证池满503/恢复，原运行时端口读到预算8/12、Chat6秒和入口false/true/false，预算计数键未产生。该新场景模型HTTP/计数0；旧Chat回归另4次、入口回归另3次回环合成Chat，整个命令不能写成模型0。真实外部provider调用0。

只改3主service和3既有unit文件，新1HTTP IT，合计7 Java（1新6改）；1422明确输入执行前后无漂移，对比前引用wire快照无其他差异。运行时current/check/capabilities/load五方法体逐字不变，Embedding客户端和SecurityConfiguration两保护源hash保持，未应用其待批补丁/新路径，也未跑Embedding候选HTTP。全应用unit含既有相关unit不等于候选接线已生效。

当前7自有Java+22迁移+3POM=32与6份证据HASHES_MATCH；快照1405 Java/迁移/POM与4证据另核，额外17资源/config/seed单核，pending SQL未执行。V1–V22不变，无新路由/配置键/DTO/前端/部署、现有业务库操作或提交推送。

首轮仅测试编译失败（Container注解和接口同名通配导入），0测试/容器；改显式注解导入另冻final后通过，首副本/日志保留，不累计尝试。归档器一度把旧入口gate的整数Chat计数当数组；仅修提取逻辑并校验复用已写三份不可变文件，无覆写/源代码变更或重跑。

platform-settings-authority-*20261030共8文件（6数据+主manifest/integrity），Gate均NOT_EVALUATED；主manifest SHA-256 b13fb404d494ec1f0f219befb561bb203131f4c2be699c1d54fb135d27d52ec2，快照b86d33fb2b0f035b3f972e0478e0877749a00ead25ec7eb0db2e3226c0e690ec。summary/snapshot-inputs归档case/状态/事实、源字节hash与XML/日志hash，不留原环境、JWT/密码或完整日志。哈希只证明声明范围时点完整性。

B21其他检索/阈值/限流/保留参数与管理UI、正式provider/数据质量/容量、多实例/全角色验收及系统Gate仍待。此项仅补既有可用参数的管理事务权限边界，不宣称新增参数可用或永久原子撤权。
