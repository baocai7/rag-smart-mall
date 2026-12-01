<script setup lang="ts">
/**
 * AddressPage：收货地址管理页组件。
 * 支持收货地址列表展示、新增与编辑表单校验提交、设为默认地址以及删除确认弹窗交互。
 */
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import AsyncState from '@/components/common/AsyncState.vue'
import AppButton from '@/components/common/AppButton.vue'
import ConfirmActionDialog from '@/components/common/ConfirmActionDialog.vue'
import FormErrorSummary from '@/components/common/FormErrorSummary.vue'
import { notify } from '@/app/notify'
import {
  createAddress,
  listAddresses,
  removeAddress,
  setDefaultAddress,
  updateAddress,
} from '@/api/domains/account/account.api'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useFormSubmit } from '@/composables/useFormSubmit'
import { isValidPhone, normalizePhone } from '@/utils/account'
import { DEMO_REGIONS, formatRegionLabel, regionKey } from '@/utils/regions'
import type { UserAddress } from '@/types/commerce'

/** 异步拉取当前用户的收货地址列表 */
const {
  data: addresses,
  state,
  error,
  execute: load,
  cancel,
} = useAsyncTask((signal) => listAddresses(signal))
const { submitting, fieldErrors, formError, submit, resetErrors } = useFormSubmit()

const formOpen = ref(false)
const editingId = ref<string | undefined>()
const pendingDelete = ref<UserAddress | null>(null)
const deleting = ref(false)
const summary = ref<HTMLElement | null>(null)

const form = reactive({
  receiver: '',
  phone: '',
  regionKey: regionKey(DEMO_REGIONS[0]),
  detail: '',
  addressLabel: '',
  isDefault: false,
})

/** 规范化地址列表数据，确保始终返回数组 */
const list = computed(() => addresses.value || [])

/**
 * 根据地区编码键值查找对应的省市区条目。
 * @param key 省市区组合键值
 * @returns 匹配的地区对象，未命中时回退为首个默认地区
 */
function regionOf(key: string) {
  return DEMO_REGIONS.find((item) => regionKey(item) === key) || DEMO_REGIONS[0]
}

/**
 * 获取地址的场景标签（优先使用自定义标签，否则根据地区与详细地址关键字自动推断）。
 * @param addr 收货地址对象
 * @returns 场景标签文本，无匹配时返回空字符串
 */
function addressSceneLabel(addr: UserAddress) {
  if (addr.addressLabel) return addr.addressLabel
  const blob = `${formatRegionLabel(addr)} ${addr.detailMasked}`
  if (/大学|学校|公寓|宿舍|学院/.test(blob)) return '学校'
  if (/小区|家园|花苑/.test(blob)) return '住宅'
  if (/园区|大厦|写字楼|公司|办公/.test(blob)) return '公司'
  return ''
}

/**
 * 打开新增地址表单，重置表单字段与校验错误（无现有地址时默认勾选设为默认）。
 */
function openCreate() {
  editingId.value = undefined
  Object.assign(form, {
    receiver: '',
    phone: '',
    regionKey: regionKey(DEMO_REGIONS[0]),
    detail: '',
    addressLabel: '',
    isDefault: list.value.length === 0,
  })
  resetErrors()
  formOpen.value = true
}

/**
 * 打开编辑地址表单，回填区域编码与标签并要求用户重新输入脱敏字段。
 * @param addr 待编辑的收货地址
 */
function openEdit(addr: UserAddress) {
  editingId.value = addr.id
  // Masked list fields must not be submitted; require full re-entry.
  Object.assign(form, {
    receiver: '',
    phone: '',
    regionKey: regionKey(addr),
    detail: '',
    addressLabel: addr.addressLabel || '',
    isDefault: addr.isDefault,
  })
  resetErrors()
  formOpen.value = true
}

/**
 * 执行客户端表单校验，检查收货人、11 位手机号和详细地址是否合法。
 * @returns 字段级错误映射对象
 */
function clientErrors() {
  const errors: Record<string, string> = {}
  if (!form.receiver.trim()) errors.receiver = '请输入收货人'
  if (!isValidPhone(form.phone)) errors.phone = '请输入有效的 11 位手机号'
  if (!form.detail.trim()) errors.detail = '请输入详细地址'
  return errors
}

/**
 * 提交保存收货地址（新建或更新），校验失败时聚焦错误摘要，成功后刷新列表并关闭表单。
 */
async function onSave() {
  const local = clientErrors()
  if (Object.keys(local).length) {
    resetErrors()
    Object.assign(fieldErrors, local)
    formError.value = '请修正表单后重试'
    requestAnimationFrame(() => summary.value?.querySelector<HTMLElement>('[role="alert"]')?.focus())
    return
  }
  const region = regionOf(form.regionKey)
  try {
    await submit(async () => {
      const payload = {
        receiver: form.receiver.trim(),
        phone: normalizePhone(form.phone),
        provinceCode: region.provinceCode,
        cityCode: region.cityCode,
        districtCode: region.districtCode,
        detail: form.detail.trim(),
        addressLabel: form.addressLabel.trim() || undefined,
      }
      if (editingId.value) {
        await updateAddress(editingId.value, payload)
        if (form.isDefault && !list.value.find((a) => a.id === editingId.value)?.isDefault) {
          await setDefaultAddress(editingId.value)
        }
      } else {
        await createAddress({ ...payload, isDefault: form.isDefault })
      }
      addresses.value = await listAddresses()
      formOpen.value = false
      notify.success('地址已保存')
    })
  } catch {
    requestAnimationFrame(() => summary.value?.querySelector<HTMLElement>('[role="alert"]')?.focus())
  }
}

/**
 * 确认删除待删除的收货地址，调用删除接口后刷新列表并提示成功。
 */
async function confirmDelete() {
  if (!pendingDelete.value) return
  deleting.value = true
  try {
    await removeAddress(pendingDelete.value.id)
    addresses.value = await listAddresses()
    pendingDelete.value = null
    notify.success('已删除地址')
  } finally {
    deleting.value = false
  }
}

/**
 * 关闭触发事件所在地址卡片的 `<details>` 更多操作菜单。
 * @param event 按钮点击事件
 */
function closeAddressMenu(event: Event) {
  const details = (event.currentTarget as HTMLElement).closest('details')
  if (details) details.open = false
}

/**
 * 将指定地址设为默认收货地址，关闭菜单并刷新地址列表。
 * @param addr 目标收货地址
 * @param event 按钮点击事件
 */
async function setDefault(addr: UserAddress, event: Event) {
  closeAddressMenu(event)
  await setDefaultAddress(addr.id)
  addresses.value = await listAddresses()
  notify.success('已设为默认地址')
}

/**
 * 请求删除指定地址，关闭菜单并打开确认删除弹窗。
 * @param addr 待删除的收货地址
 * @param event 按钮点击事件
 */
function requestDelete(addr: UserAddress, event: Event) {
  closeAddressMenu(event)
  pendingDelete.value = addr
}

/** 页面挂载时加载收货地址列表 */
onMounted(() => {
  void load()
})

/** 页面卸载时取消未完成的地址列表请求 */
onUnmounted(() => {
  cancel()
})
</script>

<template>
  <div class="address-page">
  <div class="address-page-head account-page-head">
    <div><h1>收货地址</h1></div>
    <div class="account-page-head__actions">
      <button class="btn btn--text btn--sm address-add-link" type="button" @click="openCreate">
        <span aria-hidden="true">＋</span> 新增地址
      </button>
    </div>
  </div>

  <section v-if="formOpen" class="address-form" aria-labelledby="address-form-title">
    <div class="address-form__head">
      <div>
        <h2 id="address-form-title">{{ editingId ? '编辑收货地址' : '新增收货地址' }}</h2>
        <p v-if="editingId">
          接口不返回明文收件信息，请重新填写完整收货人、手机号与详细地址。历史订单仍使用下单时的地址快照。
        </p>
        <p v-else>填写配送信息。历史订单仍使用下单时的地址快照。</p>
      </div>
      <button type="button" aria-label="关闭地址表单" @click="formOpen = false">×</button>
    </div>
    <div ref="summary">
      <FormErrorSummary
        v-if="formError"
        :errors="Object.keys(fieldErrors).length ? fieldErrors : { form: formError }"
      />
    </div>
    <div class="address-form__grid">
      <div class="field" :class="{ 'has-error': fieldErrors.receiver }">
        <label for="address-receiver">收货人 <b>*</b></label>
        <input id="address-receiver" v-model="form.receiver" autocomplete="name" placeholder="姓名" />
      </div>
      <div class="field" :class="{ 'has-error': fieldErrors.phone }">
        <label for="address-phone">手机号 <b>*</b></label>
        <input id="address-phone" v-model="form.phone" type="tel" inputmode="numeric" autocomplete="tel" placeholder="11 位手机号" />
      </div>
      <div class="field">
        <label for="address-region">所在地区 <b>*</b></label>
        <select id="address-region" v-model="form.regionKey" autocomplete="address-level1">
          <option v-for="item in DEMO_REGIONS" :key="regionKey(item)" :value="regionKey(item)">{{ item.label }}</option>
        </select>
      </div>
      <div class="field" :class="{ 'has-error': fieldErrors.detail }">
        <label for="address-detail">详细地址 <b>*</b></label>
        <input id="address-detail" v-model="form.detail" autocomplete="street-address" placeholder="街道、楼栋、门牌号" />
      </div>
      <div class="field">
        <label for="address-label">地址标签</label>
        <input id="address-label" v-model="form.addressLabel" maxlength="32" placeholder="如：家 / 公司 / 学校" />
      </div>
    </div>
    <label v-if="!editingId || !list.find((a) => a.id === editingId)?.isDefault" class="address-default-check">
      <input v-model="form.isDefault" type="checkbox" />
      设为默认收货地址
    </label>
    <div class="address-form__actions">
      <AppButton type="button" size="small" :loading="submitting" @click="onSave">保存地址</AppButton>
      <AppButton type="button" variant="ghost" size="small" :disabled="submitting" @click="formOpen = false">取消</AppButton>
    </div>
  </section>

  <AsyncState
    :status="state"
    :error="error"
    empty-title="还没有收货地址"
    empty-description="添加后可在结算时选择。他人地址对你不可见。"
    @retry="load"
  >
    <section class="address-book" aria-label="地址列表">
      <div class="address-list">
        <article
          v-for="addr in list"
          :key="addr.id"
          class="address-card"
          :class="{ 'address-card--default': addr.isDefault }"
        >
          <div class="address-card__identity">
            <div class="address-card__avatar" aria-hidden="true">{{ addr.receiverMasked.slice(0, 1) || '收' }}</div>
            <div>
              <strong>{{ addr.receiverMasked }}</strong>
              <p>{{ addr.phoneMasked }}</p>
            </div>
          </div>
          <div class="address-card__location">
            <div class="address-card__labels">
              <span v-if="addr.isDefault" class="address-label address-label--default">默认地址</span>
              <span v-if="addressSceneLabel(addr)" class="address-label">{{ addressSceneLabel(addr) }}</span>
            </div>
            <p>{{ formatRegionLabel(addr) }}</p>
            <strong>{{ addr.detailMasked }}</strong>
          </div>
          <div class="address-card__actions">
            <button class="address-action address-action--main" type="button" @click="openEdit(addr)">编辑</button>
            <details v-if="!addr.isDefault" class="address-actions-menu">
              <summary class="address-action address-action--menu" aria-label="更多地址操作">•••</summary>
              <div class="address-actions-menu__popover">
                <button class="address-action" type="button" @click="setDefault(addr, $event)">设为默认</button>
                <button class="address-action danger" type="button" @click="requestDelete(addr, $event)">删除</button>
              </div>
            </details>
          </div>
        </article>
      </div>
      <p class="account-note">
        <svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9" /><path d="M12 11v5M12 8h.01" /></svg>
        <span>历史订单使用下单时的地址，不受后续修改影响。</span>
      </p>
    </section>
  </AsyncState>

  <ConfirmActionDialog
    :model-value="Boolean(pendingDelete)"
    title="删除地址"
    description="删除后不可恢复。历史订单仍保留当时的地址快照。"
    confirm-text="删除"
    danger
    :busy="deleting"
    @update:model-value="(open) => { if (!open) pendingDelete = null }"
    @confirm="confirmDelete"
  />
  </div>
</template>
