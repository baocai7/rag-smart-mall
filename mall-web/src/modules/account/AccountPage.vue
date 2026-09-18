<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { orderApi } from '@/api/commerce'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const pendingPay = ref(0)
const shipped = ref(0)

onMounted(async () => {
  if (!auth.user?.id) return
  await cart.load()
  const orders = await orderApi.list(auth.user.id, 'ALL')
  pendingPay.value = orders.filter((o) => o.status === 'PENDING_PAYMENT').length
  shipped.value = orders.filter((o) => o.status === 'SHIPPED').length
})

function logout() {
  auth.logout()
  router.push('/login')
}
</script>

<template>
  <div class="page-container account">
    <p class="typo-caption eyebrow">个人中心</p>
    <h1 class="typo-h1">你好，{{ auth.user?.displayName }}</h1>
    <p class="typo-caption">账号 {{ auth.user?.account }}</p>

    <div class="grid">
      <button type="button" class="tile" @click="router.push('/orders?status=PENDING_PAYMENT')">
        <strong>{{ pendingPay }}</strong>
        <span>待支付订单</span>
      </button>
      <button type="button" class="tile" @click="router.push('/orders?status=SHIPPED')">
        <strong>{{ shipped }}</strong>
        <span>待收货</span>
      </button>
      <button type="button" class="tile" @click="router.push('/cart')">
        <strong>{{ cart.totalQty }}</strong>
        <span>购物车</span>
      </button>
    </div>

    <div class="links">
      <el-button @click="router.push('/orders')">全部订单</el-button>
      <el-button @click="router.push('/account/addresses')">收货地址</el-button>
      <el-button @click="router.push('/assistant')">会话 / AI</el-button>
      <el-button type="danger" plain @click="logout">退出登录</el-button>
    </div>
  </div>
</template>

<style scoped>
.account {
  padding: 28px 0 48px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

h1 {
  margin: 0 0 6px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin: 24px 0;
}

.tile {
  border: 1px solid var(--border);
  background: var(--bg-surface);
  border-radius: var(--radius-md);
  padding: 20px;
  text-align: left;
  cursor: pointer;
  box-shadow: var(--shadow-sm);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.tile:hover {
  transform: translateY(-2px);
  border-color: var(--brand);
  box-shadow: var(--shadow-md);
}

.tile strong {
  display: block;
  font-size: 28px;
  font-family: var(--font-en);
  margin-bottom: 6px;
}

.links {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

@media (max-width: 700px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
