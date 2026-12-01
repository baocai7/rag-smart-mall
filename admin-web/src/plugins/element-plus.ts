/**
 * Element Plus 按需注册插件
 * 集中注册常用 Element Plus 组件、图标、v-loading 指令及全局消息挂载属性
 */
import {
  ElButton,
  ElInput,
  ElSelect,
  ElOption,
  ElTable,
  ElTableColumn,
  ElPagination,
  ElDialog,
  ElDrawer,
  ElForm,
  ElFormItem,
  ElMessage,
  ElMessageBox,
  ElNotification,
  ElTag,
  ElIcon,
  ElUpload,
  ElDatePicker,
  ElTimePicker,
  ElCascader,
  ElSwitch,
  ElRadio,
  ElRadioGroup,
  ElCheckbox,
  ElCheckboxGroup,
  ElInputNumber,
  ElPopover,
  ElTooltip,
  ElTree,
  ElMenu,
  ElSubMenu,
  ElMenuItem,
  ElMenuItemGroup,
  ElDropdown,
  ElDropdownMenu,
  ElDropdownItem,
  ElAvatar,
  ElBreadcrumb,
  ElBreadcrumbItem,
  ElProgress,
  ElAlert,
  ElCard,
  ElDivider,
  ElEmpty,
  ElResult,
  ElSteps,
  ElStep,
  ElCollapse,
  ElCollapseItem,
  ElTabs,
  ElTabPane,
  ElTimeline,
  ElTimelineItem,
  ElBadge,
  ElRate,
  ElSlider,
  ElColorPicker,
  ElTransfer,
  ElCalendar,
  ElDescriptions,
  ElDescriptionsItem,
  ElStatistic,
  ElImage,
  ElBacktop,
  ElAffix,
  ElAnchor,
  ElAnchorLink,
  ElLoading
} from 'element-plus'
// 仅导入下方 icons 数组使用的图标，统一提供组件名注册入口。
import {
  Search,
  Refresh,
  Plus,
  Edit,
  Delete,
  Check,
  Close,
  Filter,
  Timer,
  Star,
  User,
  Document,
  Files,
  Upload
} from '@element-plus/icons-vue'
import type { App } from 'vue'

/** 全局注册的 Element Plus 基础与业务组件列表 */
const components = [
  ElButton,
  ElInput,
  ElSelect,
  ElOption,
  ElTable,
  ElTableColumn,
  ElPagination,
  ElDialog,
  ElDrawer,
  ElForm,
  ElFormItem,
  ElTag,
  ElIcon,
  ElUpload,
  ElDatePicker,
  ElTimePicker,
  ElCascader,
  ElSwitch,
  ElRadio,
  ElRadioGroup,
  ElCheckbox,
  ElCheckboxGroup,
  ElInputNumber,
  ElPopover,
  ElTooltip,
  ElTree,
  ElMenu,
  ElSubMenu,
  ElMenuItem,
  ElMenuItemGroup,
  ElDropdown,
  ElDropdownMenu,
  ElDropdownItem,
  ElAvatar,
  ElBreadcrumb,
  ElBreadcrumbItem,
  ElProgress,
  ElAlert,
  ElCard,
  ElDivider,
  ElEmpty,
  ElResult,
  ElSteps,
  ElStep,
  ElCollapse,
  ElCollapseItem,
  ElTabs,
  ElTabPane,
  ElTimeline,
  ElTimelineItem,
  ElBadge,
  ElRate,
  ElSlider,
  ElColorPicker,
  ElTransfer,
  ElCalendar,
  ElDescriptions,
  ElDescriptionsItem,
  ElStatistic,
  ElImage,
  ElBacktop,
  ElAffix,
  ElAnchor,
  ElAnchorLink
]

/** 全局注册的 Element Plus 图标组件列表 */
const icons = [
  Search,
  Refresh,
  Plus,
  Edit,
  Delete,
  Check,
  Close,
  Filter,
  Timer,
  Star,
  User,
  Document,
  Files,
  Upload
]

/** 扩展 Vue 组件实例全局属性类型，提供选项式 API 的消息/弹窗快捷调用 */
declare module 'vue' {
  interface ComponentCustomProperties {
    $message: typeof ElMessage
    $alert: typeof ElMessageBox.alert
    $confirm: typeof ElMessageBox.confirm
    $prompt: typeof ElMessageBox.prompt
    $notify: typeof ElNotification
  }
}

/**
 * 向 Vue 应用实例注册 Element Plus 组件、图标、指令与全局提示方法
 *
 * @param app Vue 应用实例
 */
export function registerElementPlus(app: App) {
  components.forEach(component => {
    app.component(component.name as string, component)
  })

  icons.forEach(icon => {
    app.component(icon.name as string, icon)
  })

  // 注册 v-loading 指令
  app.directive('loading', ElLoading.directive)

  // 挂载消息与弹窗方法到全局属性
  app.config.globalProperties.$message = ElMessage
  app.config.globalProperties.$alert = ElMessageBox.alert
  app.config.globalProperties.$confirm = ElMessageBox.confirm
  app.config.globalProperties.$prompt = ElMessageBox.prompt
  app.config.globalProperties.$notify = ElNotification
}

export {
  ElMessage,
  ElMessageBox,
  ElNotification
}
