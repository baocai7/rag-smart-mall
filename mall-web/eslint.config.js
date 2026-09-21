import js from '@eslint/js'
import globals from 'globals'
import tseslint from 'typescript-eslint'
import pluginVue from 'eslint-plugin-vue'

export default tseslint.config(
  {
    ignores: [
      'dist/**',
      'node_modules/**',
      'src/auto-imports.d.ts',
      'src/components.d.ts',
      'src/api/generated/**',
      'public/mockServiceWorker.js',
    ],
  },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  ...pluginVue.configs['flat/essential'],
  {
    files: ['**/*.vue'],
    languageOptions: {
      parserOptions: {
        parser: tseslint.parser,
      },
    },
  },
  {
    files: [
      'src/api/domains/**/*.ts',
      'src/api/http/**/*.ts',
      'src/api/stream/**/*.ts',
      'src/app/**/*.ts',
      'src/stores/auth.ts',
      'src/stores/cart.ts',
      'src/stores/cartBadge.ts',
      'src/stores/assistantUi.ts',
      'src/composables/useAsyncTask.ts',
      'src/composables/useFormSubmit.ts',
      'src/composables/usePagination.ts',
      'src/composables/useQueryState.ts',
      'src/composables/useRequestScope.ts',
      'src/composables/useSseChat.ts',
      'src/composables/useUpload.ts',
      'src/composables/useAddToCart.ts',
      'src/composables/useAssistantChat.ts',
      'src/composables/useShoppingGuide.ts',
      'src/utils/catalog.ts',
      'src/components/common/**/*.{ts,vue}',
      'src/components/layout/**/*.{ts,vue}',
      'src/components/commerce/**/*.{ts,vue}',
      'src/layouts/AuthLayout.vue',
      'src/layouts/PortalShell.vue',
      'src/layouts/AccountShell.vue',
      'src/modules/auth/**/*.{ts,vue}',
      'src/modules/catalog/**/*.{ts,vue}',
      'src/modules/account/**/*.{ts,vue}',
      'src/modules/cart/CartPage.vue',
      'src/modules/cart/CheckoutPage.vue',
      'src/modules/order/PayResultPage.vue',
      'src/modules/order/OrderListPage.vue',
      'src/modules/order/OrderDetailPage.vue',
      'src/modules/order/AfterSalePage.vue',
      'src/modules/common/AssistantPage.vue',
      'src/modules/common/FrameworkCanvas.vue',
      'src/modules/common/NotFoundPage.vue',
      'src/utils/datetime.ts',
      'src/utils/order.ts',
      'src/utils/assistant-sessions.ts',
      'src/utils/privacy.ts',
      'src/components/ai/**/*.{ts,vue}',
    ],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['@/mocks', '@/mocks/*'],
              message: 'C-end production code must not import mocks. Use MSW at the HTTP boundary.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['src/modules/**/*.{ts,vue}'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          paths: [{ name: 'axios', message: 'Pages must use domain APIs, not axios.' }],
        },
      ],
    },
  },
  {
    languageOptions: {
      globals: { ...globals.browser, ...globals.node },
    },
    rules: {
      'vue/multi-word-component-names': 'off',
      '@typescript-eslint/no-unused-vars': [
        'error',
        { argsIgnorePattern: '^_', varsIgnorePattern: '^_' },
      ],
    },
  },
)
