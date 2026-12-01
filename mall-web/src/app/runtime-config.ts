import { z } from 'zod'

/** 读取 Vite 注入的前端公开变量：数值转为正整数，字符串开关显式转布尔值；这里不读取环境文件。 */
const EnvSchema = z.object({
  VITE_APP_TITLE: z.string().min(1),
  VITE_APP_ENV: z.enum(['development', 'test', 'staging', 'production']),
  VITE_API_BASE_URL: z.string().startsWith('/'),
  VITE_REQUEST_TIMEOUT_MS: z.coerce.number().int().positive(),
  VITE_UPLOAD_TIMEOUT_MS: z.coerce.number().int().positive(),
  VITE_SSE_FIRST_EVENT_TIMEOUT_MS: z.coerce.number().int().positive(),
  VITE_SSE_HEARTBEAT_TIMEOUT_MS: z.coerce.number().int().positive(),
  VITE_ENABLE_MOCK: z
    .enum(['true', 'false'])
    .transform((value) => value === 'true'),
  VITE_USE_REAL_ACCOUNT_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_CATEGORY_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_PRODUCT_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_CART_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_CHECKOUT_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_ORDER_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_USE_REAL_SEARCH_API: z
    .enum(['true', 'false'])
    .default('false')
    .transform((value) => value === 'true'),
  VITE_ENABLE_DEVTOOLS: z
    .enum(['true', 'false'])
    .transform((value) => value === 'true'),
  VITE_RELEASE: z.string().min(1),
})

// 模块加载即校验配置，失败会阻止 bootstrap；预发和生产环境额外禁止启用 Mock。
const parsed = EnvSchema.safeParse(import.meta.env)

if (!parsed.success) {
  const details = parsed.error.issues
    .map((issue) => `${issue.path.join('.')}: ${issue.message}`)
    .join('; ')
  throw new Error(`Invalid frontend runtime config: ${details}`)
}

if (
  parsed.data.VITE_ENABLE_MOCK &&
  (parsed.data.VITE_APP_ENV === 'staging' || parsed.data.VITE_APP_ENV === 'production')
) {
  throw new Error('VITE_ENABLE_MOCK must be false in staging and production')
}

export const runtimeConfig = Object.freeze(parsed.data)

export type RuntimeConfig = typeof runtimeConfig
