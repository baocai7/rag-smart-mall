import { fileURLToPath } from 'node:url'
import fs from 'node:fs'
import path from 'node:path'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const src = path.join(root, 'src')
const blocked = [
  'api/domains',
  'api/http',
  'api/stream',
  'app',
  'composables/useAsyncTask.ts',
  'composables/useFormSubmit.ts',
  'composables/usePagination.ts',
  'composables/useQueryState.ts',
  'composables/useRequestScope.ts',
  'composables/useSseChat.ts',
  'composables/useUpload.ts',
  'composables/useAddToCart.ts',
  'utils/catalog.ts',
  'components/common',
  'components/layout',
  'components/commerce',
  'layouts/AuthLayout.vue',
  'layouts/PortalShell.vue',
  'layouts/AccountShell.vue',
  'modules/auth',
  'modules/catalog',
  'modules/account',
  'modules/cart/CartPage.vue',
  'modules/cart/CheckoutPage.vue',
  'modules/order/PayResultPage.vue',
  'modules/order/OrderListPage.vue',
  'modules/order/OrderDetailPage.vue',
  'modules/order/AfterSalePage.vue',
  'utils/datetime.ts',
  'utils/order.ts',
  'utils/assistant-sessions.ts',
  'utils/privacy.ts',
  'components/ai',
  'composables/useAssistantChat.ts',
  'composables/useShoppingGuide.ts',
  'modules/common/AssistantPage.vue',
  'modules/common/FrameworkCanvas.vue',
  'modules/common/NotFoundPage.vue',
  'stores/auth.ts',
  'stores/cart.ts',
  'stores/assistantUi.ts',
  'stores/cartBadge.ts',
]
const importRe = /from\s+['"]@\/mocks(?:\/|['"])/

function walk(dir, files = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) walk(full, files)
    else if (/\.(ts|vue)$/.test(entry.name)) files.push(full)
  }
  return files
}

const offenders = walk(src).filter((file) => {
  const rel = path.relative(src, file).replaceAll('\\', '/')
  if (!blocked.some((prefix) => rel === prefix || rel.startsWith(`${prefix}/`))) return false
  const text = fs.readFileSync(file, 'utf8')
  return importRe.test(text)
})

if (offenders.length) {
  console.error('C-end production files must not import @/mocks/*:\n' + offenders.map((f) => path.relative(root, f)).join('\n'))
  process.exit(1)
}
