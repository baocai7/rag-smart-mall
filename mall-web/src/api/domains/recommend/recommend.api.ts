import { httpClient } from '@/api/http/client'
import type { RecommendItem } from './recommend.types'

export type { RecommendItem } from './recommend.types'

export function fetchHomeRecommendations(signal?: AbortSignal) {
  return httpClient.get<RecommendItem[], RecommendItem[]>('/recommendations/home', {
    signal,
    cancelPrevious: true,
    requestKey: 'recommend:home',
  })
}
