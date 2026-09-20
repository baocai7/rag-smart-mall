import { setupServer } from 'msw/node'
import { portalHandlers } from './handlers'

export const server = setupServer(...portalHandlers)
