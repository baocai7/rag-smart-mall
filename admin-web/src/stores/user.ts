import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '@/api'

export type UserRole = string | number

export interface UserInfo {
  id?: number | string
  username?: string
  realName?: string
  role?: UserRole
  avatar?: string
  permissions?: string[]
}

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<UserInfo | null>(JSON.parse(localStorage.getItem('userInfo') ?? 'null') as UserInfo | null)
  const loading = ref(false)

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => userInfo.value?.role === 'admin' || userInfo.value?.role === 1)
  const username = computed(() => userInfo.value?.username || '')
  const realName = computed(() => userInfo.value?.realName || userInfo.value?.username || '用户')
  const avatar = computed(() => userInfo.value?.avatar || '')

  function setToken(newToken: string) {
    token.value = newToken
    localStorage.setItem('token', newToken)
  }

  function setUserInfo(user: UserInfo | null) {
    userInfo.value = user
    localStorage.setItem('userInfo', JSON.stringify(user))
  }

  function clearAuth() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    localStorage.removeItem('userInfo')
  }

  async function login(username: string, password: string) {
    loading.value = true
    try {
      const response = await authApi.login(username, password)
      if (response && response.code === 200 && response.data) {
        const { token: newToken, userId, username: uname, realName: rname, role } = response.data
        setToken(newToken)
        setUserInfo({ id: userId, username: uname, realName: rname, role })
      } else {
        throw new Error(response.message || '登录失败')
      }
    } catch (error) {
      console.error('Login failed:', error)
      throw error
    } finally {
      loading.value = false
    }
  }

  async function logout() {
    loading.value = true
    try {
      await authApi.logout(token.value)
    } catch (error) {
      console.error('Logout failed:', error)
    } finally {
      clearAuth()
      loading.value = false
    }
  }

  return {
    token, userInfo, loading, isLoggedIn, isAdmin,
    username, realName, avatar,
    setToken, setUserInfo, clearAuth, login, logout
  }
})
