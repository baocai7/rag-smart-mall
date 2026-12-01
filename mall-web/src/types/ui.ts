/** 异步页面展示状态，供 useAsyncTask 将数据空态和 HTTP 错误分类；不表示后端业务状态机。 */
export type AsyncUiStatus =
  | 'idle'
  | 'loading'
  | 'success'
  | 'empty'
  | 'forbidden'
  | 'notFound'
  | 'conflict'
  | 'rateLimited'
  | 'degraded'
  | 'error'
