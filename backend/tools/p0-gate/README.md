# P0 证据文件完整性核验

从项目根目录执行：

```bash
python3 backend/tools/p0-gate/verify_evidence.py \
  --output backend/docs/day65/evidence/evidence-freshness-20261024T003000.json
python3 -m unittest discover -s backend/tools/p0-gate -p 'test_*.py' -v
```

每轮使用新的时间后缀，或省略`--output`查看标准输出。工具拒绝覆盖任何已有文件。仅使用 Python 标准库，读取 Day64/Day65 `*manifest*.json` 声明的源码与证据 SHA-256，不执行 Maven、Docker、provider 或业务接口。测试只在系统临时目录创建合成夹具，不自动删除。兼容 `sources/evidence`、`sourceSha256/evidenceSha256`、`finalSourceSha256/evidenceSha256` 三种既有格式；旧 `src/` 源路径相对 `backend/smart-mall-app/`。

- `HASHES_MATCH`：声明的文件均匹配；不表示未声明的依赖未变，也不证明测试成功或系统验收通过。
- `SOURCE_CHANGED`：至少一个声明源码变化、缺失或不符合允许范围。历史结果继续保留，但须判断业务相关性并按需重新验证。
- `EVIDENCE_INVALID`：证据缺失、被改写或路径不合法。不能作为可核验的新通过证据。
- `SOURCE_ONLY`：只有源码快照，没有测试证据。
- `INVALID_MANIFEST`：格式缺失、歧义或损坏，不能解释为有效记录。

只有找到清单且所有清单均 `HASHES_MATCH` 时命令返回 0，否则返回 1。历史清单失配会保留为 1，不更新旧 hash 来伪造通过，也不据此强制重跑全部历史测试。输出始终标记 `gate=NOT_EVALUATED`，G6 还需人工判断角色/业务/依赖覆盖及正式数据/provider证据。输出只写清单路径、计数和不匹配项，不读取 `.env` 或认证目录；拒绝越界路径与符号链接。
