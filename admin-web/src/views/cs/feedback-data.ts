/**
 * B17 反馈标注领域契约与原型基线数据
 * 对照原型 mall-ui-prototype/admin/feedback.html
 */
import {
  type AnnotationCategory,
  ANNOTATION_CATEGORY_MAP,
} from '@/api/admin-feedback'

/** 已完成反馈归因标注的统计汇总数据结构 */
export interface AnnotationSummaryStats {
  totalDone: number
  knowledgeGap: number
  retrievalError: number
  dataConflict: number
  qualityIssue: number
  invalid: number
}

/** 原型基线统计数据（接口不可用时用于演示汇总栏） */
export const DEMO_ANNOTATION_SUMMARY: AnnotationSummaryStats = {
  totalDone: 12,
  knowledgeGap: 5,
  retrievalError: 3,
  dataConflict: 2,
  qualityIssue: 0,
  invalid: 2,
}

/**
 * 格式化反馈归因分类标签、提示文案及后续流转动作配置
 * @param category 反馈归因分类枚举值
 * @returns 包含标签文本、样式类、提示说明、动作按钮文案和目标路由的对象
 */
export function formatFeedbackCategoryTag(category?: AnnotationCategory): {
  label: string
  tagClass: string
  hint: string
  targetActionLabel: string
  targetRoute: string
} {
  if (!category || !ANNOTATION_CATEGORY_MAP[category]) {
    return {
      label: '未归类',
      tagClass: 'tag--gray',
      hint: '尚未进行归因标注',
      targetActionLabel: '立即标注',
      targetRoute: '/cs/feedback',
    }
  }

  const meta = ANNOTATION_CATEGORY_MAP[category]
  let tagClass = 'tag--blue'
  switch (category) {
    case 'KNOWLEDGE_GAP':
      tagClass = 'tag--amber'
      break
    case 'RETRIEVAL_ERROR':
      tagClass = 'tag--red'
      break
    case 'QUALITY_ISSUE':
      tagClass = 'tag--purple'
      break
    case 'DATA_CONFLICT':
      tagClass = 'tag--red'
      break
    case 'INVALID':
      tagClass = 'tag--gray'
      break
  }

  return {
    label: meta.label,
    tagClass,
    hint: meta.hint,
    targetActionLabel: meta.targetActionLabel,
    targetRoute: meta.targetRoute,
  }
}

/**
 * 根据反馈归因分类生成操作成功后的引导提示文案
 * @param category 反馈归因分类枚举值
 * @returns 面向运营人员的流转结果提示文本
 */
// 只选择固定提示文案，不创建补充任务、不通知运营，也不执行后续页面动作。
export function resolveFeedbackActionNotice(category: AnnotationCategory): string {
  switch (category) {
    case 'KNOWLEDGE_GAP':
      return '已标注：知识缺失 → 已创建补充任务'
    case 'RETRIEVAL_ERROR':
      return '已标注：检索错误 → 已转黄金集排查'
    case 'QUALITY_ISSUE':
      return '已标注：回答质量差 → 已转 Prompt 优化'
    case 'DATA_CONFLICT':
      return '已标注：知识文档与商品数据冲突 → 已通知运营核对'
    case 'INVALID':
      return '已标注：无效反馈'
    default:
      return '已完成反馈标注'
  }
}
