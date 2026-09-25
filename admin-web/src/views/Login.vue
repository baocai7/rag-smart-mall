<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElForm, ElFormItem, ElInput, ElButton, ElCheckbox, ElIcon } from 'element-plus';
import type { FormInstance, FormRules } from 'element-plus';
import { User, Lock, View, Hide, Sunny, Moon, Monitor } from '@element-plus/icons-vue';
import { useUserStore } from '@/stores/user';
import type { UserInfo } from '@/stores/user';
import { usePermissionStore } from '@/stores/permission';
import { useSettingsStore } from '@/stores/settings';

interface LoginForm {
  username: string;
  password: string;
  rememberMe: boolean;
}

const router = useRouter();
const userStore = useUserStore();
const permissionStore = usePermissionStore();
const settingsStore = useSettingsStore();
const loginFormRef = ref<FormInstance | null>(null);
const loginForm = ref<LoginForm>({
  username: '',
  password: '',
  rememberMe: false
});
const loading = ref<boolean>(false);
const showPassword = ref<boolean>(false);

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
};

/**
 * 登录模式开关。
 *
 * - 默认走 **Mock 登录**：无需后端即可使用页面；
 * - 当 `VITE_ENABLE_MOCK` 显式设为 `'false'` 时，改走真实接口。
 *
 * 真实链路：`userStore.login(username, password)` → `POST /auth/login`
 * 请求体为后端真实契约 `{ account, password }`（表单字段 `username` 即后端 `account`），
 * 返回 `AuthSessionResponse`，token 取 `accessToken`，随后自动装载角色 / 权限 / 菜单。
 *
 * 切换方式：在 `admin-web/.env.local` 写入 `VITE_ENABLE_MOCK=false`，无需改动本文件。
 */
const USE_MOCK_LOGIN = import.meta.env.VITE_ENABLE_MOCK !== 'false';

const handleLogin = async (): Promise<void> => {
  if (!loginFormRef.value) return;

  const valid = await loginFormRef.value.validate().catch(() => false);
  if (!valid) return;

  loading.value = true;
  try {
    if (USE_MOCK_LOGIN) {
      const mockToken = 'mock-token-' + Date.now();
      const mockUser: UserInfo = {
        id: 1,
        username: loginForm.value.username || 'admin',
        realName: loginForm.value.username || '管理员',
        role: 'admin',
        roles: ['PLATFORM_ADMIN']
      };

      userStore.setToken(mockToken);
      userStore.setUserInfo(mockUser);
      // Mock 模式下同样走一遍「角色 → 菜单」链路，便于验证侧边栏按角色渲染
      permissionStore.applyRoles(['PLATFORM_ADMIN']);
    } else {
      // 真实链路：/auth/login 成功后自动装载角色与菜单（见 stores/user.ts 的 login）
      await userStore.login(loginForm.value.username, loginForm.value.password);
    }

    ElMessage.success('登录成功');
    router.push('/home');
  } catch (error) {
    console.error('登录失败:', error);
    ElMessage.error('登录失败，请检查用户名和密码');
  } finally {
    loading.value = false;
  }
};

const togglePassword = (): void => {
  showPassword.value = !showPassword.value;
};

const isDark = ref<boolean>(document.documentElement.classList.contains('dark'));
const themeMode = ref<string>(localStorage.getItem('theme-mode') || 'auto');

const applyThemeMode = (mode: string): void => {
  themeMode.value = mode;
  if (mode === 'dark') {
    isDark.value = true;
  } else if (mode === 'light') {
    isDark.value = false;
  } else {
    isDark.value = window.matchMedia('(prefers-color-scheme: dark)').matches;
  }
  settingsStore.setThemeMode(mode === 'auto' ? (isDark.value ? 'dark' : 'light') : mode);
};

const handleSystemThemeChange = (e: MediaQueryListEvent): void => {
  if (themeMode.value === 'auto') {
    isDark.value = e.matches;
    settingsStore.setThemeMode(e.matches ? 'dark' : 'light');
  }
};

const handleThemeModeChange = (mode: string | number | boolean | object): void => {
  applyThemeMode(String(mode));
};

const colorSwatches: string[] = settingsStore.presetColors;

const themeColor = ref<string>(settingsStore.themeColor);

const applyThemeColor = (color: string): void => {
  themeColor.value = color;
  settingsStore.setThemeColor(color);
};

const handleColorChange = (color: string): void => {
  applyThemeColor(color);
};

onMounted(() => {
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', handleSystemThemeChange);

  const savedMode = settingsStore.themeMode || 'auto';
  if (savedMode === 'auto') {
    applyThemeMode('auto');
  } else {
    applyThemeMode(savedMode);
  }
  themeColor.value = settingsStore.themeColor;
});
onUnmounted(() => {
  window.matchMedia('(prefers-color-scheme: dark)').removeEventListener('change', handleSystemThemeChange);
});
</script>

<template>
  <!-- 对齐原型 admin/login.html：深色画布 + 居中白色表单卡 -->
  <div class="login-page">
    <div class="theme-actions">
      <el-popover placement="bottom" :width="200" trigger="click">
        <template #reference>
          <div class="action-icon">
            <svg viewBox="0 0 24 24" width="18" height="18" class="icon"><path fill="currentColor" d="M12 22C6.49 22 2 17.51 2 12S6.49 2 12 2s10 4.04 10 9c0 1.22-.92 2.26-2.09 2.45l-1.9.31c-.34.05-.59.34-.59.69 0 .4.32.73.72.73h.36c1.38 0 2.5 1.12 2.5 2.5C21 19.93 16.97 22 12 22zm0-18c-4.41 0-8 3.59-8 8s3.59 8 8 8c3.86 0 7-1.57 7-3.5 0-.28-.22-.5-.5-.5h-.36c-1.5 0-2.72-1.22-2.72-2.73 0-1.4.99-2.6 2.37-2.82l1.9-.31c.15-.02.26-.16.26-.32C19.95 6.64 16.39 4 12 4zm-4.5 9c-.83 0-1.5-.67-1.5-1.5S6.67 10 7.5 10s1.5.67 1.5 1.5S8.33 13 7.5 13zm2.5-4c-.83 0-1.5-.67-1.5-1.5S9.17 6 10 6s1.5.67 1.5 1.5S10.83 9 10 9zm4 0c-.83 0-1.5-.67-1.5-1.5S13.17 6 14 6s1.5.67 1.5 1.5S14.83 9 14 9zm2.5 4c-.83 0-1.5-.67-1.5-1.5S15.67 10 16.5 10s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"></path></svg>
          </div>
        </template>
        <div class="color-swatches">
          <div
            v-for="color in colorSwatches"
            :key="color"
            class="color-swatch"
            :class="{ 'is-active': color === themeColor }"
            :style="{ backgroundColor: color }"
            @click="handleColorChange(color)"
          ></div>
        </div>
      </el-popover>

      <el-dropdown trigger="click" @command="handleThemeModeChange">
        <div class="action-icon">
          <el-icon v-if="themeMode === 'light'"><Sunny /></el-icon>
          <el-icon v-else-if="themeMode === 'dark'"><Moon /></el-icon>
          <el-icon v-else><Monitor /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="light" :class="{ 'is-active': themeMode === 'light' }">
              <el-icon><Sunny /></el-icon> 浅色模式
            </el-dropdown-item>
            <el-dropdown-item command="dark" :class="{ 'is-active': themeMode === 'dark' }">
              <el-icon><Moon /></el-icon> 深色模式
            </el-dropdown-item>
            <el-dropdown-item command="auto" :class="{ 'is-active': themeMode === 'auto' }">
              <el-icon><Monitor /></el-icon> 跟随系统
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <div class="login-card">
      <span class="login-logo">{{ settingsStore.systemName }}</span>
      <p class="login-caption">仅限授权运营与管理人员登录，全部操作将记入审计日志</p>

      <el-form
        :model="loginForm"
        :rules="loginRules"
        ref="loginFormRef"
        class="login-form"
      >
        <el-form-item prop="username" label="工号 / 用户名">
          <el-input
            v-model="loginForm.username"
            placeholder="请输入工号"
            autocomplete="username"
            clearable
          >
            <template #prefix>
              <el-icon><User /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item prop="password" label="密码">
          <el-input
            v-model="loginForm.password"
            :type="showPassword ? 'text' : 'password'"
            placeholder="请输入密码"
            autocomplete="current-password"
            clearable
          >
            <template #prefix>
              <el-icon><Lock /></el-icon>
            </template>
            <template #suffix>
              <el-icon class="password-toggle" @click="togglePassword">
                <component :is="showPassword ? Hide : View"/>
              </el-icon>
            </template>
          </el-input>
        </el-form-item>

        <div class="form-actions">
          <el-checkbox v-model="loginForm.rememberMe">记住我</el-checkbox>
          <el-button link class="forgot-btn">忘记密码</el-button>
        </div>

        <el-button
          type="primary"
          class="login-submit"
          :loading="loading"
          @click="handleLogin"
        >
          登 录
        </el-button>
      </el-form>

      <div class="notice notice--warn login-notice">
        连续失败 5 次将锁定账号 10 分钟；账号停用、锁定状态会显示具体原因（401/403 语义区分）。
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 24px;
  background: var(--auth-canvas);
}

.login-card {
  position: relative;
  z-index: 10;
  width: min(100%, 420px);
  padding: 36px;
  background: var(--surface);
  border-radius: var(--r-lg);
  box-shadow: var(--shadow-3);
}

.login-logo {
  display: block;
  margin-bottom: 8px;
  text-align: center;
  font-size: 17px;
  font-weight: 650;
  color: var(--ink);
  white-space: nowrap;
}

.login-caption {
  margin-bottom: 26px;
  text-align: center;
  font-size: var(--fs-small);
  color: var(--muted);
}

.login-form {
  display: flex;
  flex-direction: column;
}

:deep(.el-form-item) {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  margin-bottom: 18px;
}

:deep(.el-form-item__label) {
  padding: 0 0 7px;
  font-size: var(--fs-small);
  font-weight: 700;
  line-height: 1.4;
  color: var(--muted);
}

:deep(.el-form-item__content) {
  width: 100%;
  margin-left: 0 !important;
}

/* 原型 .field input 为 48px 高 */
:deep(.el-input__wrapper) {
  min-height: 48px;
  padding-inline: 14px;
}

.form-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
}

.forgot-btn {
  font-size: var(--fs-small);
  color: var(--muted);
}

.forgot-btn:hover {
  color: var(--cta-dark);
}

/* 提升一级权重，避免被全局 .el-button 尺寸覆盖 */
.login-page .login-submit {
  width: 100%;
  min-height: 48px;
  padding-inline: 24px;
  font-size: var(--fs-body);
}

.login-notice {
  margin-top: 22px;
}

.theme-actions {
  position: fixed;
  top: 18px;
  right: 18px;
  z-index: 100;
  display: flex;
  gap: 6px;
}

.action-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--r-sm);
  color: rgba(255, 255, 255, .7);
  font-size: 18px;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.action-icon .el-icon {
  font-size: 18px;
}

.action-icon:hover {
  color: #fff;
  background: rgba(255, 255, 255, .12);
}

.color-swatches {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 8px;
  padding: 4px;
}

.color-swatch {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  cursor: pointer;
  transition: transform 0.2s;
}

.color-swatch:hover {
  transform: scale(1.1);
}

.color-swatch.is-active {
  box-shadow: 0 0 0 3px var(--cta-soft);
  border: 1px solid var(--surface);
}

.password-toggle {
  cursor: pointer;
}

.password-toggle:hover {
  color: var(--cta);
}
</style>
