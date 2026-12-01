<script setup lang="ts">
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElForm, ElFormItem, ElInput, ElButton, ElCheckbox, ElCarousel, ElCarouselItem, ElIcon, ElTag } from 'element-plus';
import type { FormInstance, FormRules } from 'element-plus';
import { User, Lock, View, Hide, Sunny, Moon, Monitor } from '@element-plus/icons-vue';
import { useUserStore } from '@/stores/user';
import type { UserInfo } from '@/stores/user';
import { usePermissionStore } from '@/stores/permission';
import { useSettingsStore } from '@/stores/settings';
import topographySvg from '@/assets/topography.svg';

// Illustrations
import Illustration1 from '@/components/Login/Illustration1.vue';
import Illustration2 from '@/components/Login/Illustration2.vue';
import Illustration3 from '@/components/Login/Illustration3.vue';

interface LoginForm {
  username: string;
  password: string;
  rememberMe: boolean;
}

interface TextureMaskParams {
  size: string;
  x: number;
  y: number;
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

const demoAccounts = [
  { label: '超级管理员', username: 'admin', password: 'Admin123456!' },
  { label: '商品运营', username: 'product_ops', password: 'Admin123456!' },
  { label: '仓储履约', username: 'order_ops', password: 'Admin123456!' },
  { label: '客服代表', username: 'cs_agent', password: 'Admin123456!' },
];

// 仅把演示账号填入表单；是否认证以及使用 Mock 还要经过后续登录分支。
const fillDemoAccount = (username: string, password: string): void => {
  loginForm.value.username = username;
  loginForm.value.password = password;
  ElMessage.info(`已填入账号：${username}`);
};

// 先做表单校验，再按 USE_MOCK_LOGIN 选择本地演示或 Store 登录；finally 恢复提交状态。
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

// Texture background logic
const textureMaskParams = reactive<TextureMaskParams>({
  size: '666px 666px',
  x: 0,
  y: 0,
});

const isDark = ref<boolean>(document.documentElement.classList.contains('dark'));
const themeMode = ref<string>(localStorage.getItem('theme-mode') || 'auto');

// 登录页主题沿用 settings Store；这里只处理浏览器外观，不影响认证流程。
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

const textureStyle = computed(() => {
  return {
    filter: isDark.value ? 'invert(0.18)' : 'invert(0.9)',
    maskImage: `radial-gradient(circle 200px at ${textureMaskParams.x}px ${textureMaskParams.y}px, #f0f 0%, transparent 100%)`,
    WebkitMaskImage: `radial-gradient(circle 200px at ${textureMaskParams.x}px ${textureMaskParams.y}px, #f0f 0%, transparent 100%)`,
  };
});

function updateTexturePosition(x: number, y: number): void {
  textureMaskParams.x = x;
  textureMaskParams.y = y;
}

function onMouseMove(e: MouseEvent): void {
  updateTexturePosition(e.clientX, e.clientY);
}

function onTouchMove(e: TouchEvent): void {
  const touch = e.touches[0];
  if (!touch) return;
  updateTexturePosition(touch.clientX, touch.clientY);
}

// 挂载后注册指针与系统主题监听，卸载回调负责移除这些事件。
onMounted(() => {
  window.addEventListener('mousemove', onMouseMove);
  window.addEventListener('touchmove', onTouchMove);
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
  window.removeEventListener('mousemove', onMouseMove);
  window.removeEventListener('touchmove', onTouchMove);
  window.matchMedia('(prefers-color-scheme: dark)').removeEventListener('change', handleSystemThemeChange);
});
</script>

<template>
  <div class="login-page">
    <div class="login-bg-base"
      :style="{
        'mask-image': `url(${topographySvg})`,
        '-webkit-mask-image': `url(${topographySvg})`,
        'mask-repeat': 'repeat',
        'mask-size': textureMaskParams.size,
        '-webkit-mask-repeat': 'repeat',
        '-webkit-mask-size': textureMaskParams.size,
      }">
    </div>
    
    <div class="login-bg-texture"
      :style="{
        'background-image': `url(${topographySvg})`,
        'background-size': textureMaskParams.size,
        '-webkit-mask-repeat': 'no-repeat',
        'mask-repeat': 'no-repeat',
        ...textureStyle,
      }">
    </div>
    
    <div class="login-container">
      <div class="login-wrapper">
        <div class="login-left hidden-sm-and-down">
          <el-carousel :interval="4000" arrow="never" indicator-position="none" class="login-carousel">
            <el-carousel-item>
              <div class="carousel-item-content">
                <Illustration1 />
              </div>
            </el-carousel-item>
            <el-carousel-item>
              <div class="carousel-item-content">
                <Illustration2 />
              </div>
            </el-carousel-item>
            <el-carousel-item>
              <div class="carousel-item-content">
                <Illustration3 />
              </div>
            </el-carousel-item>
          </el-carousel>
        </div>
        
        <div class="login-right">
          <div class="theme-actions">
            <el-popover placement="bottom" :width="200" trigger="click">
              <template #reference>
                <div class="action-icon">
                  <svg viewBox="0 0 24 24" width="1.2em" height="1.2em" class="icon"><path fill="currentColor" d="M12 22C6.49 22 2 17.51 2 12S6.49 2 12 2s10 4.04 10 9c0 1.22-.92 2.26-2.09 2.45l-1.9.31c-.34.05-.59.34-.59.69 0 .4.32.73.72.73h.36c1.38 0 2.5 1.12 2.5 2.5C21 19.93 16.97 22 12 22zm0-18c-4.41 0-8 3.59-8 8s3.59 8 8 8c3.86 0 7-1.57 7-3.5 0-.28-.22-.5-.5-.5h-.36c-1.5 0-2.72-1.22-2.72-2.73 0-1.4.99-2.6 2.37-2.82l1.9-.31c.15-.02.26-.16.26-.32C19.95 6.64 16.39 4 12 4zm-4.5 9c-.83 0-1.5-.67-1.5-1.5S6.67 10 7.5 10s1.5.67 1.5 1.5S8.33 13 7.5 13zm2.5-4c-.83 0-1.5-.67-1.5-1.5S9.17 6 10 6s1.5.67 1.5 1.5S10.83 9 10 9zm4 0c-.83 0-1.5-.67-1.5-1.5S13.17 6 14 6s1.5.67 1.5 1.5S14.83 9 14 9zm2.5 4c-.83 0-1.5-.67-1.5-1.5S15.67 10 16.5 10s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"></path></svg>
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
          <div class="login-form-container">
            <div class="form-header">
              <h2 class="form-title">登&nbsp;录</h2>
              <p class="form-subtitle">SIGN IN</p>
            </div>
            
            <el-form 
              :model="loginForm" 
              :rules="loginRules" 
              ref="loginFormRef" 
              class="login-form"
            >
              <el-form-item prop="username" label="账号">
                <el-input 
                  v-model="loginForm.username" 
                  placeholder="请输入账号" 
                  size="large"
                  class="custom-input"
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
                  size="large"
                  class="custom-input"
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
              
              <div class="submit-action">
                <el-button 
                  type="primary" 
                  class="submit-btn" 
                  :loading="loading" 
                  @click="handleLogin" 
                  size="large"
                >
                  登&nbsp;录
                </el-button>
              </div>

              <div class="demo-accounts-panel">
                <div class="demo-title">演示账号快捷填入：</div>
                <div class="demo-chips">
                  <el-tag
                    v-for="acc in demoAccounts"
                    :key="acc.username"
                    class="demo-chip"
                    type="info"
                    effect="plain"
                    @click="fillDemoAccount(acc.username, acc.password)"
                  >
                    {{ acc.label }} ({{ acc.username }})
                  </el-tag>
                </div>
              </div>
              

            </el-form>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  display: flex;
  height: 100vh;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  background-color: #f9f9f9;
  transition: background-color 0.3s;
  /* 预留安全边距，避免小高度场景（如打开 DevTools）贴边 */
  padding: 24px;
}

html.dark .login-page {
  background-color: #171717;
}

.login-bg-base {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background-color: rgba(229, 229, 229, 0.45);
  transition: background-color 0.3s;
}

html.dark .login-bg-base {
  background-color: rgba(38, 38, 38, 0.5);
}

.login-bg-texture {
  pointer-events: none;
  position: absolute;
  inset: 0;
  z-index: 10;
  transition: filter 0.3s;
}

.login-container {
  position: relative;
  z-index: 50;
  display: flex;
  /*
    使用 min-height 保证包含演示账号面板时内容不被裁切，
    同时结合 max-height 适配视口高度。
  */
  min-height: 540px;
  max-height: calc(100vh - 48px);
  width: 800px;
  justify-content: center;
  border-radius: 4px;
  box-shadow: 0 10px 15px -3px rgba(0, 0, 0, 0.1), 0 4px 6px -2px rgba(0, 0, 0, 0.05);
}

.login-wrapper {
  display: flex;
  width: 100%;
  height: 100%;
  background: white;
  border-radius: 4px;
  overflow: hidden;
}

.login-left {
  flex: 1;
  background-color: #f2f2f2;
  padding: 24px 0 24px 24px;
  color: var(--el-color-primary);
  transition: background-color 0.3s;
}

html.dark .login-left {
  background-color: #262626;
}

.login-carousel {
  height: 100%;
  width: 100%;
}

:deep(.el-carousel__container) {
  height: 100%;
  width: 100%;
}

.carousel-item-content {
  display: flex;
  height: 100%;
  width: 100%;
  align-items: center;
  justify-content: center;
  padding: 20px;
}

.carousel-item-content :deep(svg) {
  width: 100%;
  height: auto;
  max-width: 380px;
  max-height: 380px;
  color: var(--el-color-primary, #6366f1);
}

.login-right {
  position: relative;
  display: flex;
  width: 100%;
  flex-direction: column;
  background-color: white;
  padding: 32px 32px;
  overflow-y: auto;
  transition: background-color 0.3s;
}

html.dark .login-right {
  background-color: #1f1f1f;
}

@media (min-width: 640px) {
  .login-right {
    width: 340px;
  }
}

.hidden-sm-and-down {
  display: flex;
}

@media (max-width: 640px) {
  .hidden-sm-and-down {
    display: none;
  }
  .login-container {
    width: 100%;
    margin: 0 24px;
    height: auto;
  }
}

.theme-actions {
  position: absolute;
  top: 16px;
  right: 16px;
  display: flex;
  gap: 12px;
  z-index: 100;
}

.action-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 4px;
  cursor: pointer;
  color: #606266;
  font-size: 20px;
  transition: all 0.3s;
}

.action-icon .el-icon {
  font-size: 20px;
}

.action-icon:hover {
  background-color: #f3f4f6;
  color: var(--el-color-primary);
}

html.dark .action-icon {
  color: #9ca3af;
}

html.dark .action-icon:hover {
  background-color: #374151;
  color: var(--el-color-primary);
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
  transition: transform 0.2s, box-shadow 0.2s;
}

.color-swatch:hover {
  transform: scale(1.1);
}

.color-swatch.is-active {
  box-shadow: 0 0 0 3px rgba(var(--el-color-primary-rgb), 0.3);
  border: 1px solid white;
}

.form-header {
  margin-top: 0;
  margin-bottom: 20px;
}

.form-title {
  font-size: 24px;
  font-weight: normal;
  margin: 0;
  color: #333;
}

html.dark .form-title {
  color: #e5e5e5;
}

.form-subtitle {
  color: #9ca3af;
  margin: 4px 0 0;
  font-size: 14px;
  transition: color 0.3s;
}

html.dark .form-subtitle {
  color: #737373;
}

.login-form {
  display: flex;
  flex-direction: column;
}

:deep(.el-form-item__label) {
  padding-bottom: 4px;
  line-height: normal;
}

:deep(.el-form-item) {
  display: flex;
  flex-direction: column;
  margin-bottom: 14px;
  align-items: flex-start;
}

:deep(.el-form-item__content) {
  width: 100%;
  margin-left: 0 !important;
}

.form-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: -2px;
  margin-bottom: 10px;
}

.forgot-btn {
  font-size: 12px;
  color: #606266;
}

.submit-action {
  margin-top: 8px;
}

.submit-btn {
  width: 100%;
  border-radius: 4px;
  background-color: var(--el-color-primary) !important;
  border-color: var(--el-color-primary) !important;
  box-shadow: none !important;
  background-image: none !important;
}

.submit-btn:hover {
  opacity: 0.9;
  transform: none !important;
}

.quick-login {
  margin-top: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* 视口高度偏小（常见于打开浏览器 DevTools）时再进一步收紧间距，避免底部被裁剪 */
@media (max-height: 720px) {
  .login-right {
    padding: 24px 28px;
  }
  .form-header {
    margin-bottom: 16px;
  }
  :deep(.el-form-item) {
    margin-bottom: 12px;
  }
  .quick-login {
    margin-top: 10px;
  }
}

.quick-login .el-button {
  font-size: 12px;
  color: #606266;
}

.divider {
  margin: 0 8px;
  height: 12px;
  border-right: 1px solid #d1d5db;
  transition: border-color 0.3s;
}

.password-toggle {
  cursor: pointer;
}

.password-toggle:hover {
  color: var(--el-color-primary);
}

.demo-accounts-panel {
  margin-top: 16px;
  padding: 10px 12px;
  background-color: var(--el-fill-color-lighter, #f5f7fa);
  border-radius: 8px;
  border: 1px dashed var(--el-border-color, #e4e7ed);
}

.demo-title {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  margin-bottom: 6px;
}

.demo-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.demo-chip {
  cursor: pointer;
  transition: all 0.2s;
  user-select: none;
}

.demo-chip:hover {
  color: var(--el-color-primary, #409eff);
  border-color: var(--el-color-primary, #409eff);
  transform: translateY(-1px);
}
</style>
