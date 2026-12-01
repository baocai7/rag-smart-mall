/**
 * @module api/knowledge
 * 智能客服知识库管理 API 入口。
 * 当前统一转发自演示数据库层（`@/mocks/knowledge-db`），提供知识源与索引任务管理能力。
 */
export {
  listKnowledgeSources,
  listKnowledgeJobs,
  getKnowledgeJob,
  getKnowledgeSource,
  uploadKnowledgeSource,
  retryKnowledgeJob,
  resetKnowledgeDemo,
  type UploadKnowledgeInput,
} from '@/mocks/knowledge-db'
