<script setup lang="ts">
/** 本地用户与角色演示管理；操作人从当前后台状态取值，用于模拟审计，不构成服务端身份凭证。 */
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { assignUserRoles, listPlatformUsers, resetUserCredential, setUserStatus } from '@/api/platform'
import { useAuthStore } from '@/stores/auth'
import type { AdminRole } from '@/types/auth'
import type { PlatformUser } from '@/types/platform'
import { ROLE_LABEL } from '@/types/platform'

const auth = useAuthStore()
const loading = ref(true)
const busyId = ref('')
const q = ref('')
const items = ref<PlatformUser[]>([])

const roleDrawer = ref(false)
const editing = ref<PlatformUser | null>(null)
const draftRoles = ref<AdminRole[]>([])
const allRoles: AdminRole[] = ['ADMIN', 'OPS', 'WAREHOUSE', 'CS']

function actor() {
  return auth.adminUser?.account || 'admin'
}

async function load() {
  loading.value = true
  try {
    items.value = await listPlatformUsers(q.value)
  } finally {
    loading.value = false
  }
}

function statusTone(status: PlatformUser['status']) {
  return status === 'ACTIVE' ? 'status-tag--success' : 'status-tag--muted'
}

async function toggleStatus(row: PlatformUser | Record<string, unknown>) {
  const user = row as PlatformUser
  const next = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionLabel = next === 'DISABLED' ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(
      `确认${actionLabel}用户 ${user.account}？变更将即时影响后台菜单权限。`,
      `${actionLabel}用户`,
      { type: 'warning' },
    )
  } catch {
    return
  }
  busyId.value = user.id
  try {
    await setUserStatus(user.id, next, actor())
    ElMessage.success(`已${actionLabel}，请相关账号重新登录以拉取最新权限`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  } finally {
    busyId.value = ''
  }
}

/** 确认后调用模拟重置并一次展示生成的临时字符串；当前 Mock 不修改真实认证系统。 */
async function onReset(row: PlatformUser | Record<string, unknown>) {
  const user = row as PlatformUser
  try {
    await ElMessageBox.confirm(
      `将为 ${user.account} 生成临时密码（仅本次展示）。确认重置？`,
      '重置凭证',
      { type: 'warning' },
    )
  } catch {
    return
  }
  busyId.value = user.id
  try {
    const { tempPassword } = await resetUserCredential(user.id, actor())
    await ElMessageBox.alert(
      `临时密码：${tempPassword}\n请立即离线交付用户，页面不会再次显示明文。`,
      '凭证已重置',
      { confirmButtonText: '已抄录' },
    )
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '重置失败')
  } finally {
    busyId.value = ''
  }
}

/** 复制角色数组作为抽屉草稿，避免勾选时直接修改表格行。 */
function openRoles(row: PlatformUser | Record<string, unknown>) {
  const user = row as PlatformUser
  editing.value = user
  draftRoles.value = [...user.roles]
  roleDrawer.value = true
}

/** 携带读取时版本提交，冲突或其它错误后刷新列表；当前 Mock 校验最后一位管理员保护。 */
async function saveRoles() {
  if (!editing.value) return
  busyId.value = editing.value.id
  try {
    await assignUserRoles(editing.value.id, draftRoles.value, editing.value.version, actor())
    ElMessage.success('角色已更新，变更即时生效（需重新拉取权限）')
    roleDrawer.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
    await load()
  } finally {
    busyId.value = ''
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B20"
      title="用户权限"
      description="查询、禁用、重置凭证与角色分配。保护最后一位活跃管理员；变更后提示重新拉取权限。"
    />

    <div class="filters">
      <el-input
        v-model="q"
        clearable
        placeholder="账号 / 姓名 / 角色"
        style="width: 220px"
        @keyup.enter="load"
      />
      <el-button class="btn-brand" @click="load">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载用户…" />
    <EmptyState v-else-if="!items.length" title="无匹配用户" action-text="清空" @action="q = ''; load()" />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
            <p class="mono">{{ row.account }} · {{ row.id }}</p>
          </template>
        </el-table-column>
        <el-table-column label="角色" min-width="200">
          <template #default="{ row }">
            <span v-for="r in row.roles" :key="r" class="role-chip">{{ ROLE_LABEL[r as AdminRole] }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-tag" :class="statusTone(row.status)">
              {{ row.status === 'ACTIVE' ? '启用' : '禁用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="160">
          <template #default="{ row }">
            <span class="mono">
              {{ row.lastLoginAt ? new Date(row.lastLoginAt).toLocaleString('zh-CN') : '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="70">
          <template #default="{ row }">
            <span class="mono">v{{ row.version }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" :loading="busyId === row.id" @click="openRoles(row)">
              角色
            </el-button>
            <el-button text type="primary" :loading="busyId === row.id" @click="onReset(row)">
              重置凭证
            </el-button>
            <el-button
              text
              :type="row.status === 'ACTIVE' ? 'danger' : 'primary'"
              :loading="busyId === row.id"
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="roleDrawer" title="分配角色" size="400px">
      <p v-if="editing" class="typo-caption">
        {{ editing.name }}（{{ editing.account }}）· 当前版本 v{{ editing.version }}
      </p>
      <el-checkbox-group v-model="draftRoles" class="role-group">
        <el-checkbox v-for="r in allRoles" :key="r" :label="r" :value="r">
          {{ ROLE_LABEL[r] }}
        </el-checkbox>
      </el-checkbox-group>
      <el-button
        class="btn-brand"
        style="width: 100%; margin-top: 20px"
        :loading="!!busyId"
        @click="saveRoles"
      >
        保存并即时生效
      </el-button>
    </el-drawer>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

p {
  margin: 2px 0 0;
}

.role-chip {
  display: inline-block;
  margin: 0 6px 4px 0;
  padding: 2px 8px;
  font-size: 12px;
  background: var(--brand-soft);
  color: var(--brand);
  border-radius: 6px;
}

.role-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}
</style>
