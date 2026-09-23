<script setup lang="ts">
import { computed, nextTick, reactive, watch } from 'vue'
import { useRoute } from 'vue-router'
import { notify } from '@/app/notify'
import { useAuthStore } from '@/stores/auth'
import { isValidPhone, maskPhone } from '@/utils/account'
import { clearGuideSessions } from '@/utils/assistant-sessions'
import { readPrivacyPrefs, writePrivacyPrefs } from '@/utils/privacy'

const auth = useAuthStore()
const route = useRoute()
const prefs = reactive(readPrivacyPrefs(auth.user?.id))

const phoneLabel = computed(() => {
  const account = auth.user?.account || ''
  return isValidPhone(account) ? maskPhone(account) : account || '未绑定'
})

const consentNote = computed(() =>
  prefs.rememberGuide
    ? '已开启：导购会记住你在对话中显式说过的场景、预算与品牌偏好，用于后续多轮追问。偏好只留在本机。'
    : '已关闭：导购不再保存本机偏好会话，下次对话将重新询问需求。',
)

watch(
  () => ({ ...prefs }),
  (next) => {
    writePrivacyPrefs(next, auth.user?.id)
  },
  { deep: true },
)

watch(
  () => prefs.rememberGuide,
  (on) => {
    notify.info(on ? '已开启导购偏好记忆' : '已关闭导购偏好记忆')
  },
)

const displayName = computed(() => auth.user?.displayName || '未设置')
const accountLabel = computed(() => {
  const account = auth.user?.account || ''
  if (!account) return '未绑定'
  return isValidPhone(account) ? maskPhone(account) : account
})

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

function planned(label: string) {
  notify.info(`${label}为规划中能力，需后端隐私任务接口后才开放，不会假装已经提交。`)
}

function clearLocalGuide() {
  if (!prefs.rememberGuide) {
    notify.info('导购偏好记忆已关闭')
    return
  }
  clearGuideSessions(auth.user?.id)
  notify.success('已清除本机导购会话记录，不影响订单数据')
}
</script>

<template>
  <div class="privacy-page">
    <div class="account-page-head">
      <div>
        <span class="micro">ACCOUNT SETTINGS</span>
        <h1>账号与隐私</h1>
        <p>管理登录安全、推荐偏好和个人数据。导出、改密与注销仍为规划中。</p>
      </div>
    </div>

    <section id="privacy-profile" class="setting-group">
      <div class="setting-group__head">个人资料</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>昵称</strong>
          <p>{{ displayName }}</p>
        </div>
        <span class="caption setting-row__action">展示用</span>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录账号</strong>
          <p>{{ accountLabel }}</p>
        </div>
        <span class="caption setting-row__action">不可改</span>
      </div>
      <p class="account-note" style="margin: 0; padding: 0 4px 4px">
        <span>用户名 / 手机号注册后不可改（演示）。改绑与资料编辑接口规划中。</span>
      </p>
    </section>

    <section id="privacy-security" class="setting-group">
      <div class="setting-group__head">登录与安全</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录手机号</strong>
          <p>{{ phoneLabel }}</p>
        </div>
        <button class="setting-link" type="button" @click="planned('换绑手机号')">修改</button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录密码</strong>
          <p>建议定期更换密码，保护账户安全</p>
        </div>
        <button class="setting-link" type="button" @click="planned('修改密码')">修改密码</button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>登录保护</strong>
          <p>开关仅保存在本机；新设备短信验证尚未接入。</p>
        </div>
        <label class="setting-switch setting-row__action">
          <input v-model="prefs.loginProtect" type="checkbox" aria-label="开启登录保护" />
          <i></i>
        </label>
      </div>
    </section>

    <section id="privacy-prefs" class="setting-group">
      <div class="setting-group__head">导购与隐私</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>AI 导购偏好记忆</strong>
          <p>{{ consentNote }}</p>
        </div>
        <label class="setting-switch setting-row__action">
          <input v-model="prefs.rememberGuide" type="checkbox" aria-label="允许 AI 购物偏好记忆" />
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

    <section class="setting-group">
      <div class="setting-group__head">我的数据</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>导出个人数据</strong>
          <p>将订单、地址与 AI 会话记录打包为 JSON 文件</p>
        </div>
        <button class="btn btn--ghost btn--sm setting-row__action" type="button" @click="planned('导出个人数据')">
          申请导出
        </button>
      </div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>清除导购偏好记忆</strong>
          <p>删除本机保存的导购会话，不影响订单等交易数据</p>
        </div>
        <button class="btn btn--ghost btn--sm setting-row__action" type="button" @click="clearLocalGuide">立即清除</button>
      </div>
    </section>

    <section class="setting-group setting-group--danger">
      <div class="setting-group__head">账户注销</div>
      <div class="setting-row">
        <div class="setting-row__copy">
          <strong>注销智购账户</strong>
          <p>提交后进入 7 天冷静期，期满后个人数据将按规则匿名化。该能力规划中，不会创建虚假注销单。</p>
        </div>
        <button class="btn btn--danger-ghost btn--sm setting-row__action" type="button" @click="planned('账户注销')">
          申请注销
        </button>
      </div>
    </section>
  </div>
</template>
