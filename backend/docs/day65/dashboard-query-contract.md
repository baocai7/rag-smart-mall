# B01 工作台查询参数契约

`GET /api/v1/admin/dashboard`按解析后的参数选择已有视图。新增约束只收紧默认计数和健康视图，权限、业务筛选及有效响应不变。

| 视图 | 合法参数 |
|---|---|
| 默认计数 | 无参数；不使用view=counts别名 |
| 健康 | 只有一个view=health |
| 快捷入口 | 只有一个view=shortcuts，沿用既有约束 |
| 待办 | 单个view=tasks、必填metric及可选page/size，沿用既有严格规则 |

已获相应入口权限的调用使用未知/空/大小写错误view、重复或混合view、未知键或多余范围参数时返回400。role/userId/warehouseId、默认计数上的metric/page等也拒绝，不再静默忽略。参数以Servlet解码后的MultiValueMap检查；编码后的view/用户键及view[]不绕过白名单。

健康视图在查询健康端口前验证参数，默认计数在业务服务前验证参数。Spring对本轮混合view请求实际按首个值选择处理方法；随后控制器校验完整值列表并400，没有把未复现的路由歧义500当作缺陷。没有改路由分派、安全链、角色或仓库授权。未认证401、无入口权限403继续由既有链路决定，未授权请求不承诺先执行参数校验。

## 验证与行为收紧

真实HTTP修复前诊断记录19个非法场景，其中15个被接受为200，4个已被其他视图拒绝；诊断模式只记录事实，不算契约通过。修复只涉及AdminDashboardController与AdminDashboardHealthController两处参数校验。

最终DashboardQueryContractHttpIT的32次HTTP覆盖4种有效视图、19个非法输入均400、匿名401、消费者及伪高角色403和no-store。原DashboardRoleCountsHttpIT中的范围参数旧预期由忽略200同步为拒绝400，另22次HTTP验证业务计数、同JWT调仓及降级恢复；两项不重复累计，19项定向检查非全量单测。

本轮捕获当前应用main源码后独立构建：此前GuidePlanSnapshot与RagMessageView的两处历史编译错误已由另一聊天修正，20:28普通源码快照及叠加修复后均编译通过。并行工作区仍可变化，测试不是持续的根构建保证或完整导购/系统验收。没有使用旧23:36依赖基线替代当前源码。

证据见evidence/dashboard-query-contract-{http,summary,build-inputs,manifest,freshness}-20261025.json及扩展的dashboard-query-closeout-{counts,summary,build-inputs,manifest,freshness}-20261025.json。初份32次契约证据保持不变；最终closeout清单绑定追加的计数测试与证据。原临时日志hash仅表示归档时存在，不保证跨会话保留。
