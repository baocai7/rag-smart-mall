# 既有P0引用SSE字段映射与来源版本呈现

2026-10-30，接续历史引用32HTTP验证。修现有商城引用接线，不新增P1会话历史页面、私有文件下载或后台权限，Java生产协议不变。

## 字段与展示

真实Java citation事件发送sourceTitle、sourceVersion、pageNo、quote，sourceId/versionId/productId为字符串ID；实际wire的data为业务字段，不含内部事件封装。原客户端直读sourceFile/page/version会把标题回退为ID并漏掉版本/页码。现单条与旧批量共用映射：sourceTitle→sourceFile、sourceVersion→version、pageNo→page、quote→snippet；不做ID数字转换，保留大ID和原quote。旧sourceFile/version/page/snippet mock兼容，canonical非null字段优先。

来源版本必须正安全整数；缺失/null/0/负数/小数/数字字符串/不安全整数均不编造版本，不默认v0或当前版本。版本显示复用citationVersionLabel，助手全页/抽屉与已有CitationList均显示“来源版本 vN”，表示当时引用快照，不宣称当前ACTIVE；原商品导航、无商品引用的只读文本、旧页码/片段与样式保持，无新增文件URL。

## 验证范围

新增12个单元用例覆盖Java真实形状、canonical优先、旧mock/批量、非法版本与缺失字段、分段中文SSE及字符串大ID；新增3个DOM组件用例验证版本/页码/片段和商品跳转，无商品不新增下载，未知版本不猜测。使用现有Node22.22.2，满足项目>=20 <25；无安装/联网/真实环境读取，独立副本不含.env/auth/Git，已有依赖链接不独立固定。

额外扩展现有真实HTTP旅程的测试helper，逐字段比较两个实际SSE引用和随后持久消息HTTP引用（标题/版本/页码/quote/productId与versionId关联），并断言wire不存在客户端旧别名；不新增HTTP请求或Java生产行为。该测试与前端mock/DOM分开，不声称已部署浏览器端到端。最终1个既有完整旅程IT通过（39.037秒，12:13:40），两个实际wire citation与持久HTTP逐字段相等；此轮未跑unit，历史32HTTP为重跑，未新增请求。

仅修已存在P0引用呈现；商城历史列表DTO仍有senderType/sequenceNo/citations类型对齐及完整历史UI边界待审，不借此启用P1历史功能。B08完整版本对比/引用UI、正式质量容量、多实例、协调发布与系统Gate保持未关闭。

## 最终验证与归档

商城独立固定副本类型检查、129测试/34文件全过，新增15（unit12/组件3）；7个改动文件ESLint零错误/警告。三处版本呈现使用同一格式函数；DOM组件验证现有引用列表，助手全页/抽屉接线由类型检查与改动检查覆盖，未声称已部署浏览器验收。Vitest其余既有路径沿mock配置，不能当作真实商城联调结果。使用已有Node22.22.2，满足项目engines，未安装依赖。

Java生产代码不变，只给已通过的历史引用测试helper增加实际SSE与HTTP引用比较；1个既有旅程IT再过，0失败/错误/跳过，39.037秒，12:13:40。内部事件封装、实际wire和前端模型明确分开，实际sourceTitle/sourceVersion/pageNo/quote/productId及versionId关联已验，wire无sourceFile/page/version旧别名。此轮没有新增HTTP用例/Java单测，旧24、1459/85与管理端342不相加。

新商城7文件=3新增（格式函数/两测试）+4修改（适配器/三呈现），只改1份Java测试。商城276明确输入测试后稳定，7自有原文件匹配；无.env/auth/Git，已有node_modules链接不独立固定。后端1421输入稳定，相比上一历史阶段只有该测试helper不同，1404 Java/迁移/POM与2证据独立HASHES_MATCH，额外17资源/config/seed另核，pending SQL未执行。当前1测试+3未变Java协议锚点+22迁移+3POM=29声明输入与4证据HASHES_MATCH；TS/Vue由单独hash核对，未扩宽校验器白名单。

citation-wire-projection-*20261030共6文件（4数据+主manifest/integrity）；主manifest SHA-256 09aaa782d7d256e5884cde4c556295c08a9afe008e9207606d3d2b4efac15281，快照b746b217731f4d58de537f8611c57a7ce59f3672b67953acce026aaa6c54e879。summary/frontend-validation/snapshot-inputs/backend-workflow记录安全case、字段一致事实、输入和报告/日志hash，无真实环境、token、消息/quote原文。Gate保持NOT_EVALUATED；本项无失败尝试、部署、既有业务库操作或提交推送，V1–V22不变。
