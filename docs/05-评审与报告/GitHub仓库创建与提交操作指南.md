# GitHub 仓库创建与提交操作指南

> 项目仓库：`baocai7/rag-smart-mall`  
> 仓库地址：<https://github.com/baocai7/rag-smart-mall>  
> 可见性：Private  
> 默认分支：`main`

## 0. 本项目当前状态

- 私有仓库已经创建：<https://github.com/baocai7/rag-smart-mall>。
- 本地远程地址为 `git@github.com:baocai7/rag-smart-mall.git`，使用 SSH 认证。
- 首次提交 `caf7dc8 chore: initialize RAG smart mall project` 已推送到 `main`。
- 后续提交继续在项目根目录执行本指南第 4 节命令，无需重复创建仓库或添加远程地址。

## 1. 首次创建仓库

1. 登录 GitHub，进入 **New repository**。
2. Owner 选择 `baocai7`，Repository name 填写 `rag-smart-mall`。
3. Description 填写项目用途。
4. Visibility 选择 **Private**。
5. 不勾选 Add README，不选择 `.gitignore` 和 License。原因是本地工程已经包含 README 和忽略规则，远端初始化会造成首次推送分叉。
6. 点击 **Create repository**。

## 2. 本地首次提交

在项目根目录执行：

```bash
cd /Users/ahs/Documents/毕设

git config user.name "baocai7"
git config user.email "baocai7@users.noreply.github.com"

git status --short
git add .
git diff --cached --stat
git commit -m "chore: initialize RAG smart mall project"
```

提交前必须确认 `git status --ignored` 中以下内容处于忽略状态：

- `.idea/`、`.vscode/`、`*.iml`
- `.workbuddy/`、`.codex/`
- `target/`、`node_modules/`、`dist/`、`coverage/`
- `.env`、`.env.*`、`application-local.*`
- 日志、缓存、证书、私钥和 Docker 本地数据目录

`backend/deploy/env.example` 和 `mall-web/.env.example` 是不含真实凭据的模板，应当提交。

## 3. 绑定并推送远程仓库

```bash
git branch -M main
git remote add origin git@github.com:baocai7/rag-smart-mall.git
git push -u origin main
```

验证：

```bash
git remote -v
git status --short --branch
git log -1 --oneline
git ls-remote --heads origin main
```

预期结果：本地 `main` 跟踪 `origin/main`，工作区无未提交文件，远端 `main` 与本地 HEAD 为同一提交。

本项目实际使用 SSH 推送，已通过 `ssh -T git@github.com` 验证账号为 `baocai7`。若使用 HTTPS，GitHub 不接受账号密码，必须通过 Git Credential Manager 或 PAT 完成认证；不得把 PAT 写入远程 URL、脚本或文档。

## 4. 日常提交操作

```bash
git status
git diff
git add <本次相关文件>
git diff --cached
git commit -m "feat: describe the completed change"
git push
```

本次基础设施搭建提交建议采用：

```bash
git status --short
git diff --check
git add backend README.md docs
git diff --cached --stat
git diff --cached --name-only
git commit -m "chore: complete backend runtime foundation"
git push origin main
```

提交后用 `git status --short --branch` 和 `git ls-remote --heads origin main` 确认本地与远端一致。`backend/deploy/.env`、Maven `target/`、IDE 配置和 Docker 数据卷不得出现在暂存列表中。

提交信息建议：

| 类型 | 用途 |
|---|---|
| `feat` | 新功能 |
| `fix` | 缺陷修复 |
| `docs` | 文档调整 |
| `test` | 测试新增或修正 |
| `refactor` | 不改变行为的重构 |
| `chore` | 工程、依赖、构建或仓库维护 |

不要使用 `git add .` 后直接盲目提交。至少执行一次 `git diff --cached --stat`，并对环境文件、数据库导出、日志和二进制大文件进行复核。

## 5. 拉取与冲突处理

开始工作前：

```bash
git pull --rebase origin main
```

出现冲突时：

```bash
git status
# 手工修正冲突文件后
git add <已修正文件>
git rebase --continue
```

不使用 `git reset --hard`、强制推送或删除远程分支来处理普通冲突。私有仓库后续增加协作者时，应在 GitHub 仓库 Settings → Collaborators 中单独授权，不共享账号或 Token。

## 6. 凭据与敏感信息规则

- GitHub 密码、PAT、SSH 私钥、第三方 API Key 不写入仓库、文档、提交信息或聊天记录。
- 本地优先使用 macOS Keychain、Git Credential Manager 或 SSH Agent 保存凭据。
- 如果敏感值已经提交，仅删除工作区文件不够；必须立即吊销旧凭据，并通过历史清理流程移除泄露内容。
- 推送前可使用 `rg` 或专用 secret scanner 检查 `AKIA`、`ghp_`、`github_pat_`、私钥头和供应商 API Key 模式。

## 7. 本项目发布前检查

```bash
git status --short --ignored
find . -type f -size +20M -not -path './.git/*' -print
git diff --cached --name-only
```

当前项目约定：源码、SQL、文档、UI 原型和示例配置进入仓库；依赖、编译产物、IDE 本机状态、真实环境配置、容器数据卷和本地回滚工作区不进入仓库。
