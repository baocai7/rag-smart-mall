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

declare module 'vue' {
  interface ComponentCustomProperties {
    $message: typeof ElMessage
    $alert: typeof ElMessageBox.alert
    $confirm: typeof ElMessageBox.confirm
    $prompt: typeof ElMessageBox.prompt
    $notify: typeof ElNotification
  }
}

export function registerElementPlus(app: App) {
  components.forEach(component => {
    app.component(component.name as string, component)
  })

  icons.forEach(icon => {
    app.component(icon.name as string, icon)
  })

  // 注册 v-loading 指令
  app.directive('loading', ElLoading.directive)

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
