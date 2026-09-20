import { setupWorker } from 'msw/browser'
import { portalHandlers } from './handlers'

export const worker = setupWorker(...portalHandlers)
