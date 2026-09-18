<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()

function goHome() {
  router.push('/')
}
</script>

<template>
  <div class="auth-layout">
    <section class="auth-layout__visual" aria-label="品牌展示">
      <div class="auth-layout__slash" aria-hidden="true" />
      <div class="auth-layout__visual-content motion-rise">
        <button class="brand" type="button" @click="goHome">
          <span class="brand__signal" />
          智购
        </button>
        <p class="typo-micro label">智购会员中心</p>
        <p class="visual-line">从搜索到下单，让每一次选择都有依据</p>
        <p class="typo-caption visual-sub">
          MySQL 交易事实 · Elasticsearch 检索 · Spring AI 编排 · MCP 实时
        </p>
      </div>
    </section>

    <section class="auth-layout__form bg-atmosphere">
      <div class="auth-layout__form-card motion-rise">
        <RouterView />
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-layout {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.15fr 0.85fr;
}

.auth-layout__visual {
  position: relative;
  min-height: 100vh;
  background: url('https://images.unsplash.com/photo-1441986300917-64674bd600d8?w=1600&q=80')
    center / cover no-repeat;
  color: #fff;
  overflow: hidden;
}

.auth-layout__visual::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(
    135deg,
    rgba(22, 58, 71, 0.88) 0%,
    rgba(29, 78, 95, 0.78) 55%,
    rgba(194, 65, 12, 0.35) 100%
  );
}

.auth-layout__slash {
  display: none;
}

.auth-layout__visual-content {
  position: relative;
  z-index: 1;
  max-width: 520px;
  padding: 80px 56px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.brand {
  align-self: flex-start;
  display: flex;
  align-items: center;
  gap: 12px;
  border: 0;
  background: transparent;
  color: #fff;
  font-family: var(--font-display);
  font-size: clamp(48px, 6vw, 72px);
  font-weight: 800;
  letter-spacing: 0.04em;
  cursor: pointer;
  padding: 0;
  line-height: 1;
}

.brand__signal {
  width: 8px;
  height: 0.7em;
  background: var(--action);
  border: 0;
  border-radius: 3px;
}

.label {
  color: rgba(255, 255, 255, 0.7);
  margin: 0;
}

.visual-line {
  margin: 0;
  font-size: 22px;
  line-height: 1.45;
  font-weight: 700;
  max-width: 16em;
}

.visual-sub {
  margin: 0;
  color: rgba(255, 255, 255, 0.72);
}

.auth-layout__form {
  display: grid;
  place-items: center;
  padding: 40px 24px;
}

.auth-layout__form-card {
  width: min(100%, 400px);
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 36px 32px;
  box-shadow: var(--shadow-md);
}

@media (max-width: 900px) {
  .auth-layout {
    grid-template-columns: 1fr;
  }

  .auth-layout__visual {
    min-height: 220px;
  }

  .auth-layout__slash {
    width: 40%;
    opacity: 0.55;
  }

  .auth-layout__visual-content {
    padding: 32px 24px;
  }

  .visual-line {
    font-size: 16px;
  }
}
</style>
