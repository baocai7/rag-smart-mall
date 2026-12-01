/** Node 环境的 MSW 实例，组合完整前台 Mock 处理器；只创建实例，不在这里启动监听。 */
import { setupServer } from 'msw/node'
import { portalHandlers } from './handlers'

export const server = setupServer(...portalHandlers)
