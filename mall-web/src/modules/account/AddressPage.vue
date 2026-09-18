<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { addressApi, type Address } from '@/api/commerce'
import { useAuthStore } from '@/stores/auth'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import addressEmptyIllustration from '@/assets/illustrations/ill-address-empty.svg'

const auth = useAuthStore()
const loading = ref(true)
const list = ref<Address[]>([])
const dialog = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<string | undefined>()

const form = reactive({
  receiver: '',
  phone: '',
  province: '上海市',
  city: '上海市',
  district: '',
  detail: '',
  isDefault: false,
})

const rules: FormRules = {
  receiver: [{ required: true, message: '请输入收货人', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' },
  ],
  district: [{ required: true, message: '请输入区县', trigger: 'blur' }],
  detail: [{ required: true, message: '请输入详细地址', trigger: 'blur' }],
}

async function load() {
  if (!auth.user?.id) return
  loading.value = true
  try {
    list.value = await addressApi.list(auth.user.id)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = undefined
  Object.assign(form, {
    receiver: '',
    phone: '',
    province: '上海市',
    city: '上海市',
    district: '',
    detail: '',
    isDefault: !list.value.length,
  })
  dialog.value = true
}

function openEdit(addr: Address) {
  editingId.value = addr.id
  Object.assign(form, addr)
  dialog.value = true
}

async function save() {
  if (!formRef.value || !auth.user?.id) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  list.value = await addressApi.save(auth.user.id, { ...form, id: editingId.value })
  dialog.value = false
  ElMessage.success('已保存')
}

async function remove(addr: Address) {
  await ElMessageBox.confirm('删除后不可恢复。历史订单仍保留地址快照。', '删除地址', {
    type: 'warning',
  })
  list.value = await addressApi.remove(auth.user!.id, addr.id)
  ElMessage.success('已删除')
}

onMounted(load)
</script>

<template>
  <div class="page-container address-page">
    <div class="head">
      <div>
        <p class="typo-caption eyebrow">地址管理</p>
        <h1 class="typo-h1">收货地址</h1>
        <p class="typo-caption">下单时写入地址快照，此后修改不影响历史订单。</p>
      </div>
      <el-button type="primary" @click="openCreate">新增地址</el-button>
    </div>

    <PageLoading v-if="loading" />
    <EmptyState
      v-else-if="!list.length"
      title="还没有地址"
      description="添加收货地址，结算时可以更快确认。"
      action-text="新增地址"
      :illustration="addressEmptyIllustration"
      illustration-alt="地址卡片和定位标记"
      @action="openCreate"
    />

    <div v-else class="list">
      <article v-for="addr in list" :key="addr.id" class="card">
        <div>
          <strong>{{ addr.receiver }} {{ addr.phone }}</strong>
          <span v-if="addr.isDefault" class="status-tag status-tag--success">默认</span>
          <p class="typo-caption">
            {{ addr.province }}{{ addr.city }}{{ addr.district }} {{ addr.detail }}
          </p>
        </div>
        <div class="ops">
          <el-button text type="primary" @click="openEdit(addr)">编辑</el-button>
          <el-button text type="danger" @click="remove(addr)">删除</el-button>
        </div>
      </article>
    </div>

    <el-dialog v-model="dialog" :title="editingId ? '编辑地址' : '新增地址'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="收货人" prop="receiver">
          <el-input v-model="form.receiver" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="省" prop="province">
          <el-input v-model="form.province" />
        </el-form-item>
        <el-form-item label="市" prop="city">
          <el-input v-model="form.city" />
        </el-form-item>
        <el-form-item label="区县" prop="district">
          <el-input v-model="form.district" />
        </el-form-item>
        <el-form-item label="详细地址" prop="detail">
          <el-input v-model="form.detail" type="textarea" />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="form.isDefault">设为默认地址</el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.address-page {
  padding: 28px 0 48px;
}

.head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

h1 {
  margin: 0 0 6px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.card {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-sm);
}

.card p {
  margin: 8px 0 0;
}

.card strong {
  margin-right: 8px;
}

.ops {
  display: flex;
  align-items: flex-start;
}
</style>
