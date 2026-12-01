<script setup lang="ts">
/**
 * PrivacyPage：账号与隐私设置页组件。
 * 昵称读取/保存走账户 API；隐私偏好与注销冷静期是本地状态，手机换绑和改密仅执行页面校验与提示，未提交认证接口。
 */
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ApiError } from '@/api/http/error'
import { getProfile, updateProfile } from '@/api/domains/account/account.api'
import { notify } from '@/app/notify'
import AppButton from '@/components/common/AppButton.vue'
import AppDialog from '@/components/common/AppDialog.vue'
import { useAsyncTask } from '@/composables/useAsyncTask'
import { useFormSubmit } from '@/composables/useFormSubmit'
import { useAuthStore } from '@/stores/auth'
import { clearGuideSessions, listAssistantSessions } from '@/utils/assistant-sessions'
import {
  applyDeregistration,
  cancelDeregistration,
  type DeregistrationState,
  downloadUserDataExport,
  getDeregistrationState,
  readPrivacyPrefs,
  writePrivacyPrefs,
} from '@/utils/privacy'

const auth = useAuthStore()
const route = useRoute()
const prefs = reactive(readPrivacyPrefs(auth.user?.id))

/** 异步获取当前用户的个人资料信息 */
const {
  data: profile,
  state: profileState,
  error: profileError,
  execute: loadProfile,
  cancel: cancelProfile,
} = useAsyncTask((signal) => getProfile(signal))

const editingNickname = ref(false)
const nicknameDraft = ref('')
const { submitting, formError, submit, resetErrors } = useFormSubmit()

// 账户注销状态
const deregState = ref<DeregistrationState>(getDeregistrationState(auth.user?.id))
const deregModalVisible = ref(false)
const deregConfirmAgreed = ref(false)
/** 计算 7 天注销冷静期结束日期（YYYY-MM-DD） */
const expectedCooldownDate = computed(() => {
  const d = new Date(Date.now() + 7 * 24 * 3600 * 1000)
  return d.toISOString().slice(0, 10)
})

// 数据导出弹窗
const exportModalVisible = ref(false)
const exporting = ref(false)
const exportScopeProfile = ref(true)
const exportScopeSessions = ref(true)
const exportScopePrefs = ref(true)

// 修改手机号弹窗
const phoneModalVisible = ref(false)
const newPhone = ref('')
const smsCode = ref('')
const smsSent = ref(false)
const smsCooldown = ref(0)
let timerId: ReturnType<typeof setInterval> | null = null

// 修改密码弹窗
const passwordModalVisible = ref(false)
const oldPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const pwdError = ref('')

/** 根据导购偏好记忆开关生成说明文案 */
const consentNote = computed(() =>
  prefs.rememberGuide
    ? '已开启：导购会记住你在对话中显式说过的场景、预算与品牌偏好，用于后续多轮追问。'
    : '已关闭：导购不再保存偏好槽位，下次对话将重新询问需求。',
)

/** 深度监听隐私偏好对象变化并持久化到本地存储 */
watch(
  () => ({ ...prefs }),
  (next) => {
    writePrivacyPrefs(next, auth.user?.id)
  },
  { deep: true },
)

/** 监听导购记忆开关切换并给出即时提示 */
watch(
  () => prefs.rememberGuide,
  (on) => {
    notify.info(on ? '已开启导购偏好记忆' : '已关闭导购偏好记忆')
  },
)

/** 计算展示昵称 */
const displayName = computed(() => profile.value?.nickname || auth.user?.displayName || '未设置')
/** 计算展示登录账号 */
const accountLabel = computed(() => profile.value?.username || auth.user?.account || '未绑定')
/** 计算展示脱敏手机号 */
const phoneLabel = computed(() => profile.value?.mobileMasked || '138****8001')

/** 监听路由 query.section 参数，自动滚动到对应的设置区块 */
watch(
  () => String(route.query.section || 'security'),
  async (section) => {
    const id =
      section === 'privacy'
        ? 'privacy-prefs'
        : section === 'profile'
          ? 'privacy-profile'
          : 'privacy-security'
    await nextTick()
    document.getElementById(id)?.scrollIntoView({ block: 'start' })
  },
  { immediate: true },
)

/**
 * 清除本地存储的 AI 导购偏好记忆，并弹出成功通知。
 */
function clearLocalGuide() {
  clearGuideSessions(auth.user?.id)
  notify.success('已清除导购偏好记忆')
}

/**
 * 进入昵称编辑状态，初始化输入框草稿并重置表单错误。
 */
function startEditNickname() {
  nicknameDraft.value = profile.value?.nickname || ''
  resetErrors()
  editingNickname.value = true
}

/**
 * 取消昵称编辑，恢复展示模式并清空表单错误。
 */
function cancelEditNickname() {
  editingNickname.value = false
  resetErrors()
}

/**
 * 校验并保存新昵称，携带乐观锁版本号提交；若发生 409 版本冲突则刷新资料并提示重试。
 */
async function saveNickname() {
  const current = profile.value
  if (!current) return
  const nickname = nicknameDraft.value.trim()
  if (!nickname || nickname.length > 64) {
    formError.value = '昵称需为 1–64 个字符'
    return
  }
  try {
    await submit(async () => {
      const next = await updateProfile({ nickname, version: current.version })
      profile.value = next
      auth.setDisplayName(next.nickname)
      editingNickname.value = false
      notify.success('昵称已更新')
    })
  } catch (caught) {
    const error = caught instanceof ApiError ? caught : null
    if (error?.status === 409) {
      formError.value = '资料已被其他操作更新，请刷新后重试'
      await loadProfile()
    }
  }
}

// 导出个人数据
/**
 * 打开导出个人数据弹窗。
 */
function openExportModal() {
  exportModalVisible.value = true
}

/**
 * 按勾选的数据范围汇总个人资料、AI 会话记录与隐私配置，生成 JSON 文件并触发浏览器下载。
 */
function handleExportData() {
  exporting.value = true
  try {
    const bundle: Record<string, unknown> = {
      system: '智购 AI 商城 (Zhigo Mall)',
      version: '1.0.0',
      exportedAt: new Date().toISOString(),
      userId: auth.user?.id || 'guest',
    }

    if (exportScopeProfile.value) {
      bundle.profile = {
        nickname: displayName.value,
        username: accountLabel.value,
        mobileMasked: phoneLabel.value,
      }
    }

    if (exportScopeSessions.value) {
      bundle.assistantSessions = listAssistantSessions(auth.user?.id)
    }

    if (exportScopePrefs.value) {
      bundle.privacyPreferences = { ...prefs }
    }

    downloadUserDataExport(bundle, `zhigo-personal-data-${auth.user?.id || 'guest'}.json`)
    exportModalVisible.value = false
    notify.success('导出任务已创建，完成后将通知你下载（演示：已生成本地打包文件）')
  } catch {
    notify.error('导出失败，请重试')
  } finally {
    exporting.value = false
  }
}

// 账户注销
/**
 * 打开账户注销确认弹窗，并重置风险确认勾选状态。
 */
function openDeregModal() {
  deregConfirmAgreed.value = false
  deregModalVisible.value = true
}

/**
 * 本地记录注销申请与 7 天冷静期并更新界面；不向服务端提交注销或关闭账号。
 */
function handleConfirmDeregistration() {
  if (!deregConfirmAgreed.value) {
    notify.warning('请勾选确认已知悉注销风险')
    return
  }
  const next = applyDeregistration(auth.user?.id, 7)
  deregState.value = next
  deregModalVisible.value = false
  notify.warning(`已提交注销申请，冷静期至 ${next.cooldownUntil || '7 天后'}`)
}

/**
 * 清除本地注销申请标记并更新展示，不修改服务端账号状态。
 */
function handleCancelDeregistration() {
  cancelDeregistration(auth.user?.id)
  deregState.value = getDeregistrationState(auth.user?.id)
  notify.success('已撤销注销申请，账号恢复正常使用')
}

// 手机号修改流程
/**
 * 打开修改手机号弹窗，并清空输入与验证码倒计时状态。
 */
function openPhoneModal() {
  newPhone.value = ''
  smsCode.value = ''
  smsSent.value = false
  smsCooldown.value = 0
  phoneModalVisible.value = true
}

/**
 * 校验新手机号格式并模拟发送短信验证码，启动 60 秒重发倒计时。
 */
function sendSmsCode() {
  if (!/^1\d{10}$/.test(newPhone.value.trim())) {
    notify.warning('请输入正确的 11 位手机号码')
    return
  }
  smsSent.value = true
  smsCooldown.value = 60
  notify.info('短信验证码已发送（演示环境验证码：123456）')
  if (timerId) clearInterval(timerId)
  timerId = setInterval(() => {
    if (smsCooldown.value > 1) {
      smsCooldown.value -= 1
    } else {
      smsCooldown.value = 0
      if (timerId) clearInterval(timerId)
    }
  }, 1000)
}

/**
 * 只检查手机号格式与验证码非空后展示成功提示；不验证短信码、不保存手机号、不调用换绑接口。
 */
function confirmPhoneChange() {
  if (!/^1\d{10}$/.test(newPhone.value.trim())) {
    notify.warning('请输入正确的 11 位手机号码')
    return
  }
  if (!smsCode.value.trim()) {
    notify.warning('请输入收到的短信验证码')
    return
  }
  phoneModalVisible.value = false
  notify.success('手机号换绑成功（演示）')
}

// 密码修改流程
/**
 * 打开修改登录密码弹窗，清空密码表单字段和错误提示。
 */
function openPasswordModal() {
  oldPassword.value = ''
  newPassword.value = ''
  confirmPassword.value = ''
  pwdError.value = ''
  passwordModalVisible.value = true
}

/**
 * 只校验原密码非空、新密码长度及两次输入一致性，通过后提示成功；不校验原密码真实性，也不调用改密接口。
 */
function confirmPasswordChange() {
  pwdError.value = ''
  if (!oldPassword.value) {
    pwdError.value = '请输入原密码'
    return
  }
  if (newPassword.value.length < 6) {
    pwdError.value = '新密码长度至少需要 6 个字符'
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    pwdError.value = '两次输入的新密码不一致'
    return
  }
  passwordModalVisible.value = false
  notify.success('密码修改成功，请妥善保管新密码')
}

/** 页面挂载时加载个人资料并同步账户注销状态 */
onMounted(() => {
  void loadProfile()
  deregState.value = getDeregistrationState(auth.user?.id)
})

/** 页面卸载时取消资料请求并清理短信验证码定时器 */
onUnmounted(() => {
  cancelProfile()
  if (timerId) clearInterval(timerId)
})
</script>

<template>
  <div class="privacy-page">
    <div class="account-page-head">
      <div>
        <span class="micro">ACCOUNT SETTINGS</span>
        <h1>账号与隐私</h1>
        <p>管理登录安全、推荐偏好和个人数据。</p>
      </div>
    </div>

    <!-- 冷静期提示横幅 -->
    <div v-if="deregState.active" class="notice notice--warning mb-16 dereg-banner">
      <div class="dereg-banner__copy">
        <strong>账户注销冷静期中</strong>
        <p>
          已提交注销申请，冷静期至 <strong>{{ deregState.cooldownUntil }}</strong>。
          冷静期届满前个人数据保持冻结保护；若改变主意，可随时撤销申请。
        </p>
      </div>
      <button class="btn btn--primary btn--sm" type="button" @click="handleCancelDeregistration">
        撤销注销申请
      </button>
    </div>

    <!-- 个人资料 -->
    <section id="privacy-profile" class="setting-group">
      <div class="setting-group__head">个人资料</div>
      <p v-if="profileState === 'loading'" class="caption" style="padding: 8px 4px">正在加载资料…</p>
      <p v-else-if="profileError" class="caption" style="padding: 8px 4px; color: var(--color-danger, #c00)">
        {{ profileError.message || '资料加载失败' }}
        <button class="setting-link" type="button" @click="loadProfile">重试</button>
      </p>
      <template v-else>
        <div class="setting-row">
          <div class="setting-row__copy">
            <strong>昵称</strong>
            <p v-if="!editingNickname">{{ displayName }}</p>
            <div v-else class="field" style="margin: 8px 0 0">
              <input
                v-model="nicknameDraft"
                maxlength="64"
                aria-label="昵称"
                placeholder="1–64 个字符"
              />
              <p v-if="formError" class="error-msg">{{ formError }}</p>
            </div>
          </div>
          <div class="setting-row__action" style="display: flex; gap: 8px; align-items: center">
            <template v-if="!editingNickname">
              <button class="setting-link" type="button" @click="startEditNickname">修改</button>
            </template>
            <template v-else>
              <button class="setting-link" type="button" :disabled="submitting" @click="saveNickname">
                {{ submitting ? '保存中…' : '保存' }}
              </button>
              <button class="setting-link" type="button" :disabled="submitting" @click="cancelEditNickname">
                取消
              </button>
            </template>
          </div>
        </div>
        <div class="setting-row">
          <div class="setting-row__copy">
            <strong>登录账号</strong>
            <p>{{ accountLabel }}</p>
          </div>
          <span class="caption setting-row__action">不可改</span>
        </div>
        <p class="account-note" style="margin: 0; padding: 0 4px 4px">
          <span>用户名 / 手机号注册后不可改。昵称支持本人修改（乐观锁保护）。</span>
        </p>
      </template>
    </section>

    <!-- 登录与安全 (完全对齐 prototype privacy.html) -->
    <section id="privacy-security" class="setting-group">
      <div class="setting-group__head">登录与安全</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录手机号</strong>
          <p>{{ phoneLabel }}</p>
        </div>
        <button class="setting-link" type="button" @click="openPhoneModal">修改</button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录密码</strong>
          <p>建议定期更换密码，保护账户安全</p>
        </div>
        <button class="setting-link" type="button" @click="openPasswordModal">修改密码</button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录保护</strong>
          <p>新设备登录时需要短信验证</p>
        </div>
        <label class="setting-switch setting-row__action">
          <input v-model="prefs.loginProtect" type="checkbox" aria-label="开启登录保护" />
          <i></i>
        </label>
      </div>
    </section>

    <!-- 导购与隐私 (完全对齐 prototype privacy.html) -->
    <section id="privacy-prefs" class="setting-group">
      <div class="setting-group__head">导购与隐私</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>AI 导购偏好记忆</strong>
          <p id="consentNote">{{ consentNote }}</p>
        </div>
        <label class="setting-switch setting-row__action">
          <input
            id="consentSwitch"
            v-model="prefs.rememberGuide"
            type="checkbox"
            aria-label="允许 AI 购物偏好记忆"
          />
          <i></i>
        </label>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>首页推荐位来源</strong>
          <p>当前为热门、新品与场景规则；本课题不采集浏览行为做个性化推荐。</p>
        </div>
        <span class="tag tag--green setting-row__action">规则推荐</span>
      </div>
    </section>

    <!-- 我的数据 (完全对齐 prototype privacy.html) -->
    <section class="setting-group">
      <div class="setting-group__head">我的数据</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>导出个人数据</strong>
          <p>将订单、地址与 AI 会话记录打包为 JSON 文件</p>
        </div>
        <button class="btn btn--ghost btn--sm setting-row__action" type="button" @click="openExportModal">
          申请导出
        </button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>清除导购偏好记忆</strong>
          <p>删除 AI 会话中保存的偏好槽位，不影响订单等交易数据</p>
        </div>
        <button class="btn btn--ghost btn--sm setting-row__action" type="button" @click="clearLocalGuide">
          立即清除
        </button>
      </div>
    </section>

    <!-- 账户注销 (完全对齐 prototype privacy.html) -->
    <section class="setting-group setting-group--danger">
      <div class="setting-group__head">账户注销</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>注销智购账户</strong>
          <p>提交后进入 7 天冷静期，期满后个人数据将按规则匿名化，该操作不可恢复。</p>
        </div>
        <template v-if="!deregState.active">
          <button class="btn btn--danger-ghost btn--sm setting-row__action" type="button" @click="openDeregModal">
            申请注销
          </button>
        </template>
        <template v-else>
          <button class="btn btn--ghost btn--sm setting-row__action" type="button" @click="handleCancelDeregistration">
            撤销注销
          </button>
        </template>
      </div>
    </section>

    <!-- 导出个人数据弹窗 -->
    <AppDialog
      v-model="exportModalVisible"
      title="导出个人数据"
      width="md"
      @cancel="exportModalVisible = false"
    >
      <p class="dialog-desc">
        系统将汇整您的账户基础信息、导购与问答历史及系统偏好，打包生成标准 JSON 格式供您留存或迁移。
      </p>
      <div class="export-scope-list">
        <label class="scope-checkbox">
          <input v-model="exportScopeProfile" type="checkbox" />
          <span>账户基础资料（昵称、账号标识、手机号）</span>
        </label>
        <label class="scope-checkbox">
          <input v-model="exportScopeSessions" type="checkbox" />
          <span>AI 导购与客服问答历史记录</span>
        </label>
        <label class="scope-checkbox">
          <input v-model="exportScopePrefs" type="checkbox" />
          <span>隐私授权与偏好记忆配置</span>
        </label>
      </div>
      <template #actions>
        <AppButton variant="text" :disabled="exporting" @click="exportModalVisible = false">
          取消
        </AppButton>
        <AppButton
          :loading="exporting"
          :disabled="!exportScopeProfile && !exportScopeSessions && !exportScopePrefs"
          @click="handleExportData"
        >
          确认导出并下载
        </AppButton>
      </template>
    </AppDialog>

    <!-- 账户注销确认弹窗 -->
    <AppDialog
      v-model="deregModalVisible"
      title="高风险操作：注销智购账户"
      width="md"
      @cancel="deregModalVisible = false"
    >
      <p class="dialog-desc" style="color: var(--color-danger, #d93025)">
        提交注销申请后，账户将进入 <strong>7 天冷静期（至 {{ expectedCooldownDate }}）</strong>。
        冷静期届满后，所有个人资料、历史订单将按国家法律与平台规范进行匿名化处理，此操作<strong>不可撤销且不可恢复</strong>。
      </p>
      <div class="dereg-checklist">
        <p><strong>注销须知：</strong></p>
        <ul>
          <li>无进行中的待发货、待签收订单或售后退款流程</li>
          <li>所有优惠券、余额及历史积分将在注销后清空作废</li>
          <li>AI 导购偏好、问答历史将被永久销毁</li>
        </ul>
        <label class="scope-checkbox mt-12" style="font-weight: 500">
          <input v-model="deregConfirmAgreed" type="checkbox" />
          <span>我已充分阅读并理解上述注销风险，确认提交注销申请</span>
        </label>
      </div>
      <template #actions>
        <AppButton variant="text" @click="deregModalVisible = false">取消</AppButton>
        <AppButton
          variant="danger"
          :disabled="!deregConfirmAgreed"
          @click="handleConfirmDeregistration"
        >
          提交注销申请
        </AppButton>
      </template>
    </AppDialog>

    <!-- 修改手机号弹窗 -->
    <AppDialog
      v-model="phoneModalVisible"
      title="修改登录手机号"
      width="sm"
      @cancel="phoneModalVisible = false"
    >
      <div class="dialog-form">
        <label class="form-field">
          <span>新手机号</span>
          <input
            v-model="newPhone"
            type="tel"
            maxlength="11"
            placeholder="请输入 11 位新手机号"
          />
        </label>
        <label class="form-field">
          <span>短信验证码</span>
          <div class="sms-input-row">
            <input
              v-model="smsCode"
              type="text"
              maxlength="6"
              placeholder="6 位验证码"
            />
            <button
              class="btn btn--ghost btn--sm"
              type="button"
              :disabled="smsCooldown > 0"
              @click="sendSmsCode"
            >
              {{ smsCooldown > 0 ? `${smsCooldown}s` : '获取验证码' }}
            </button>
          </div>
        </label>
      </div>
      <template #actions>
        <AppButton variant="text" @click="phoneModalVisible = false">取消</AppButton>
        <AppButton :disabled="!newPhone || !smsCode" @click="confirmPhoneChange">
          确认换绑
        </AppButton>
      </template>
    </AppDialog>

    <!-- 修改密码弹窗 -->
    <AppDialog
      v-model="passwordModalVisible"
      title="修改登录密码"
      width="sm"
      @cancel="passwordModalVisible = false"
    >
      <div class="dialog-form">
        <label class="form-field">
          <span>原密码</span>
          <input v-model="oldPassword" type="password" placeholder="请输入当前密码" />
        </label>
        <label class="form-field">
          <span>新密码</span>
          <input v-model="newPassword" type="password" placeholder="至少 6 位字符" />
        </label>
        <label class="form-field">
          <span>确认新密码</span>
          <input v-model="confirmPassword" type="password" placeholder="再次输入新密码" />
        </label>
        <p v-if="pwdError" class="error-msg">{{ pwdError }}</p>
      </div>
      <template #actions>
        <AppButton variant="text" @click="passwordModalVisible = false">取消</AppButton>
        <AppButton
          :disabled="!oldPassword || !newPassword || !confirmPassword"
          @click="confirmPasswordChange"
        >
          保存密码
        </AppButton>
      </template>
    </AppDialog>
  </div>
</template>

<style scoped>
.privacy-page {
  padding-bottom: 32px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-12 {
  margin-top: 12px;
}
.dereg-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 14px 18px;
  background: #fef7ed;
  border: 1px solid #fbd38d;
  border-radius: 12px;
}
.dereg-banner__copy strong {
  color: #c05621;
}
.dereg-banner__copy p {
  margin: 4px 0 0;
  font-size: 13px;
  color: #7b341e;
}
.dialog-desc {
  font-size: 14px;
  line-height: 1.6;
  margin-bottom: 14px;
}
.export-scope-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  background: var(--bg, #f7f7f8);
  border-radius: 8px;
}
.scope-checkbox {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  cursor: pointer;
}
.scope-checkbox input[type='checkbox'] {
  width: 16px;
  height: 16px;
  cursor: pointer;
}
.dereg-checklist {
  font-size: 13px;
  color: var(--ink-2, #606266);
  background: #fff8f8;
  border: 1px solid #fed7d7;
  padding: 12px;
  border-radius: 8px;
}
.dereg-checklist ul {
  margin: 6px 0 10px;
  padding-left: 20px;
}
.dialog-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.form-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  color: var(--ink-2, #606266);
}
.form-field input {
  min-height: 40px;
  padding: 0 12px;
  border: 1.5px solid var(--line-strong, #dcdfe6);
  border-radius: 8px;
  font: inherit;
}
.sms-input-row {
  display: flex;
  gap: 8px;
}
.sms-input-row input {
  flex: 1;
}
.error-msg {
  color: var(--color-danger, #d93025);
  font-size: 12px;
  margin: 0;
}
</style>
