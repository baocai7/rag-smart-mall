/**
 * 侧边栏 / 顶栏导航菜单项。
 *
 * 由 `stores/permission.ts` 的 `menus` 与 `Layout/Navbar.vue`、`Layout/Sidebar.vue`
 * 的默认菜单共用，避免各处重复声明导致类型不兼容。
 */
export interface NavMenuItem {
  /** 路由路径，同时作为菜单唯一标识 */
  path: string
  /** 菜单显示名 */
  title: string
  /** Iconify 图标名，如 `mdi:home` */
  icon?: string
  /** 访问该菜单所需的权限码；为空表示不校验 */
  permission?: string
  meta?: {
    /** 是否固定在标签页栏，不可关闭 */
    affix?: boolean
    /** 是否在菜单中隐藏 */
    hidden?: boolean
  }
  /** 子菜单 */
  children?: NavMenuItem[]
}
