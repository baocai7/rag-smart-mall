<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 用户角色页有本地成员演示与直连角色覆盖两种入口。
 * 成员和权限矩阵来自静态初值，新增、启停和仓库范围只改页面；最后管理员检查依赖演示标记。
 * 直连覆盖以 API 返回为准；成员编辑会吞掉接口错误后仍改本地，不代表服务端授权已更新。
 */
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  adminUserApi,
  INITIAL_STAFF_MEMBERS,
  RBAC_MATRIX_DATA,
  type StaffMemberItem,
  type UserRoleResponse,
} from '@/api/admin-user'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type { AppRole } from '@/types/auth'

const ROLE_OPTIONS: ReadonlyArray<{ value: AppRole; label: string }> = [
  { value: 'CUSTOMER', label: '普通消费者' },
  { value: 'CUSTOMER_SERVICE', label: '客服' },
  { value: 'PRODUCT_OPERATOR', label: '商品运营' },
  { value: 'FULFILLMENT_OPERATOR', label: '仓储履约' },
  { value: 'PLATFORM_ADMIN', label: '平台管理员' },
]

const staffList = ref<StaffMemberItem[]>(JSON.parse(JSON.stringify(INITIAL_STAFF_MEMBERS)))
const rbacMatrix = ref(RBAC_MATRIX_DATA)

const asStaff = (row: unknown): StaffMemberItem => row as StaffMemberItem

// Tab: 'STAFF' (原型列表) | 'DIRECT' (直连后端覆盖)
const currentTab = ref<'STAFF' | 'DIRECT'>('STAFF')

// 编辑角色抽屉
const editDrawerVisible = ref(false)
const editingStaff = ref<StaffMemberItem | null>(null)
const editRoles = ref<AppRole[]>([])
const editSubmitting = ref(false)

// 新增成员对话框
const addDialogVisible = ref(false)
const addForm = reactive({
  name: '',
  email: '',
  roles: ['CUSTOMER_SERVICE'] as AppRole[],
  warehouseScope: '—',
})

// 直连覆盖表单
interface RoleForm {
  userId: string
  roleCodes: AppRole[]
}
const formRef = ref<FormInstance>()
const directSubmitting = ref(false)
const directForm = reactive<RoleForm>({ userId: '', roleCodes: [] })
const lastResult = ref<UserRoleResponse | null>(null)

const directRules: FormRules<RoleForm> = {
  userId: [
    { required: true, message: '请输入用户 ID', trigger: 'blur' },
    { pattern: /^\d+$/, message: '用户 ID 必须为纯数字', trigger: 'blur' },
  ],
  roleCodes: [
    { required: true, type: 'array', min: 1, message: '请至少选择一个角色', trigger: 'change' },
  ],
}

function roleLabel(value: string): string {
  return ROLE_OPTIONS.find((item) => item.value === value)?.label ?? value
}

function openEditStaff(staff: StaffMemberItem) {
  editingStaff.value = staff
  editRoles.value = [...(staff.roles as AppRole[])]
  editDrawerVisible.value = true
}

// 本地检查最后管理员和非空角色后尝试接口；接口失败被内部 catch 吞掉，仍继续更新展示。
async function saveEditStaff() {
  if (!editingStaff.value) return
  const staff = editingStaff.value

  // 最后管理员保护检查
  if (staff.isLastAdmin && !editRoles.value.includes('PLATFORM_ADMIN')) {
    ElMessage.error('最后一名管理员不可降权或移除平台管理员角色！')
    return
  }

  if (editRoles.value.length === 0) {
    ElMessage.warning('请至少保留一个角色')
    return
  }

  editSubmitting.value = true
  try {
    if (staff.userId) {
      await adminUserApi.replaceUserRoles(staff.userId, editRoles.value).catch(() => {
        // 接口失败仍继续下方本地展示更新；这条路径没有确认服务端角色已变更。
      })
    }
    staff.roles = [...editRoles.value]
    ElMessage.success(`成员 ${staff.name} 角色配置已更新`)
    editDrawerVisible.value = false
  } catch (err: unknown) {
    ElMessage.error(resolveApiErrorMessage(err, '更新角色失败'))
  } finally {
    editSubmitting.value = false
  }
}

// 仅切换本地成员状态，不禁用服务端账号或会话。
function toggleStaffStatus(staff: StaffMemberItem) {
  if (staff.isLastAdmin) {
    ElMessage.warning('最后一名管理员不可停用账号！')
    return
  }

  const nextStatus = staff.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionText = nextStatus === 'ACTIVE' ? '恢复' : '停用'

  ElMessageBox.confirm(
    `确认${actionText}成员「${staff.name}」的账号登录权限？`,
    `${actionText}账号确认`,
    {
      confirmButtonText: `确认${actionText}`,
      cancelButtonText: '取消',
      type: nextStatus === 'ACTIVE' ? 'info' : 'warning',
    },
  )
    .then(() => {
      staff.status = nextStatus
      ElMessage.success(`成员 ${staff.name} 已成功${actionText}`)
    })
    .catch(() => {})
}

// 使用本地生成 ID 追加演示成员，没有调用账号创建或仓库授权接口。
function handleAddStaff() {
  if (!addForm.name.trim() || !addForm.email.trim()) {
    ElMessage.warning('请填写成员姓名与企业邮箱')
    return
  }
  const newStaff: StaffMemberItem = {
    id: `staff-${Date.now()}`,
    userId: `${100 + staffList.value.length + 1}`,
    name: addForm.name.trim(),
    email: addForm.email.trim(),
    roles: [...addForm.roles],
    warehouseScope: addForm.warehouseScope || '—',
    status: 'ACTIVE',
    lastLogin: '刚刚创建',
  }
  staffList.value.push(newStaff)
  ElMessage.success(`成功录入新成员「${newStaff.name}」，初始角色生效`)
  addDialogVisible.value = false
  addForm.name = ''
  addForm.email = ''
  addForm.roles = ['CUSTOMER_SERVICE']
  addForm.warehouseScope = '—'
}

// 这是直接覆盖服务端角色的入口，成功提示来自返回 changed；失败不会改写 lastResult。
async function handleDirectSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  directSubmitting.value = true
  try {
    const result = await adminUserApi.replaceUserRoles(directForm.userId, [...directForm.roleCodes])
    lastResult.value = result
    ElMessage.success(result.changed ? '角色已更新' : '角色无变化')
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '更新用户角色失败'))
  } finally {
    directSubmitting.value = false
  }
}

function handleDirectReset(): void {
  formRef.value?.resetFields()
  directForm.userId = ''
  directForm.roleCodes = []
  lastResult.value = null
}
</script>

<template>
  <div data-functional-page="UserRole" class="admin-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">用户与角色</h1>
        <p class="caption">成员账号生命周期管理与基于 RBAC 的角色权限配置。</p>
      </div>
      <div class="head-actions">
        <el-button type="primary" @click="addDialogVisible = true">＋ 新增成员</el-button>
      </div>
    </div>

    <div class="tabs-bar mb-16">
      <el-radio-group v-model="currentTab" size="default">
        <el-radio-button value="STAFF">成员与权限</el-radio-button>
        <el-radio-button value="DIRECT">快捷角色覆盖</el-radio-button>
      </el-radio-group>
    </div>

    <!-- 成员与 RBAC 矩阵视图 -->
    <div v-if="currentTab === 'STAFF'" class="grid-2-layout">
      <!-- 左侧：成员表格 -->
      <div class="card table-card">
        <el-table :data="staffList" stripe style="width: 100%">
          <el-table-column label="成员" min-width="160">
            <template #default="{ row }">
              <div class="member-cell">
                <strong>{{ row.name }}</strong>
                <span class="member-email">{{ row.email }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="角色" min-width="160">
            <template #default="{ row }">
              <div class="role-tags">
                <el-tag
                  v-for="r in row.roles"
                  :key="r"
                  size="small"
                  :type="r === 'PLATFORM_ADMIN' ? 'danger' : 'info'"
                >
                  {{ roleLabel(r) }}
                </el-tag>
              </div>
            </template>
          </el-table-column>

          <el-table-column prop="warehouseScope" label="仓库授权" width="100" />

          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
                {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column prop="lastLogin" label="最近登录" width="120" />

          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <template v-if="row.isLastAdmin">
                <el-tooltip content="最后一名管理员不可停用或降权" placement="top">
                  <span class="protect-caption">最后管理员保护</span>
                </el-tooltip>
              </template>
              <template v-else>
                <el-button link type="primary" size="small" @click="openEditStaff(asStaff(row))">
                  编辑
                </el-button>
                <el-button
                  link
                  :type="asStaff(row).status === 'ACTIVE' ? 'danger' : 'success'"
                  size="small"
                  @click="toggleStaffStatus(asStaff(row))"
                >
                  {{ asStaff(row).status === 'ACTIVE' ? '停用' : '恢复' }}
                </el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <!-- 右侧：RBAC 矩阵卡片 -->
      <div class="side-panel">
        <el-card shadow="never" class="mb-14">
          <template #header>
            <div class="card-head">
              <strong>角色权限矩阵（RBAC）</strong>
            </div>
          </template>
          <el-table :data="rbacMatrix" size="small" border>
            <el-table-column prop="permission" label="权限点" min-width="110" />
            <el-table-column label="运营" width="55" align="center">
              <template #default="{ row }">{{ row.operator ? '✓' : '—' }}</template>
            </el-table-column>
            <el-table-column label="仓储" width="55" align="center">
              <template #default="{ row }">{{ row.warehouse ? '✓' : '—' }}</template>
            </el-table-column>
            <el-table-column label="客服" width="55" align="center">
              <template #default="{ row }">{{ row.cs ? '✓' : '—' }}</template>
            </el-table-column>
            <el-table-column label="管理" width="55" align="center">
              <template #default="{ row }">{{ row.admin ? '✓' : '—' }}</template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-alert
          type="warning"
          :closable="false"
          show-icon
          title="RBAC 强制审计规则"
          description="高风险操作（商品发布、知识回滚、发货、接管、配置变更）全部要求审计留痕；菜单隐藏只是体验层，后端 API 强制执行 401/403 与数据范围校验。"
        />
      </div>
    </div>

    <!-- 直连覆盖视图 -->
    <div v-else class="card panel">
      <h3 class="mb-16">按用户 ID 覆盖角色</h3>
      <el-form
        ref="formRef"
        :model="directForm"
        :rules="directRules"
        label-position="top"
        style="max-width: 560px"
      >
        <el-form-item label="用户 ID" prop="userId">
          <el-input v-model="directForm.userId" placeholder="输入纯数字用户 ID，如 101" />
        </el-form-item>

        <el-form-item label="分配角色" prop="roleCodes">
          <el-checkbox-group v-model="directForm.roleCodes">
            <el-checkbox v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value">
              {{ r.label }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="directSubmitting" @click="handleDirectSubmit">
            提交覆盖
          </el-button>
          <el-button @click="handleDirectReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        v-if="lastResult"
        type="success"
        class="mt-16"
        :title="`用户 #${lastResult.userId} 角色覆盖成功`"
        :description="`最新生效角色：${lastResult.roleCodes.join('，')}`"
        show-icon
        :closable="false"
      />
    </div>

    <!-- 编辑角色抽屉 -->
    <el-drawer data-functional-overlay="UserRole" v-model="editDrawerVisible" title="编辑成员角色" size="380px">
      <div v-if="editingStaff" class="drawer-body">
        <p class="mb-14">
          正在为 <strong>{{ editingStaff.name }}</strong> ({{ editingStaff.email }}) 分配权限角色：
        </p>

        <el-checkbox-group v-model="editRoles" class="vertical-checkboxes">
          <el-checkbox v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value">
            {{ r.label }}
          </el-checkbox>
        </el-checkbox-group>
      </div>
      <template #footer>
        <el-button type="primary" :loading="editSubmitting" @click="saveEditStaff">保存修改</el-button>
        <el-button @click="editDrawerVisible = false">取消</el-button>
      </template>
    </el-drawer>

    <!-- 新增成员弹窗 -->
    <el-dialog data-functional-overlay="UserRole" v-model="addDialogVisible" title="新增运营成员" width="480px">
      <el-form label-position="top">
        <el-form-item label="成员姓名" required>
          <el-input v-model="addForm.name" placeholder="如 运营-小李" />
        </el-form-item>
        <el-form-item label="企业邮箱" required>
          <el-input v-model="addForm.email" placeholder="如 li@mall.demo" />
        </el-form-item>
        <el-form-item label="角色授权" required>
          <el-checkbox-group v-model="addForm.roles">
            <el-checkbox v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value">
              {{ r.label }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="仓库授权范围">
          <el-select v-model="addForm.warehouseScope" style="width: 100%">
            <el-option label="— (无特定仓库)" value="—" />
            <el-option label="武汉仓" value="武汉仓" />
            <el-option label="上海仓" value="上海仓" />
            <el-option label="全部仓库" value="全部" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="handleAddStaff">确认录入</el-button>
        <el-button @click="addDialogVisible = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-page {
  padding: 8px 4px 24px;
}
.admin-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.admin-top h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: var(--ink-2);
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.5;
}
.mb-14 {
  margin-bottom: 14px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.grid-2-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 16px;
  align-items: start;
}
@media (max-width: 1100px) {
  .grid-2-layout {
    grid-template-columns: 1fr;
  }
}
.member-cell {
  display: flex;
  flex-direction: column;
}
.member-email {
  font-size: 12px;
  color: var(--ink-2);
}
.role-tags {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}
.protect-caption {
  font-size: 12px;
  color: var(--ink-2);
  cursor: help;
}
.vertical-checkboxes {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
</style>
