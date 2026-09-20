/**
 * @wangeditor/editor-for-vue 类型兜底声明。
 *
 * 该包 package.json 里虽然写了 "types": "dist/src/index.d.ts"，但同时提供了 "exports"
 * 字段且其中没有 "types" 条件；在 moduleResolution: bundler 下 TS 只会走 exports，
 * 因此官方声明文件实际解析不到，会报 TS7016（隐式 any）。
 *
 * 这里用最小代价的兜底声明放行：Editor / Toolbar 的 props、emits 保持宽松，
 * 运行时用法（v-model / :editor / :defaultConfig / mode / @onCreated / @onChange）完全不变。
 */
declare module '@wangeditor/editor-for-vue' {
  import type { DefineComponent } from 'vue'

  export const Editor: DefineComponent<any, any, any>
  export const Toolbar: DefineComponent<any, any, any>
}
