import { apiClient } from './client'
import type {
  AddSrsCardsResponse,
  DailyCardResponse,
  DailyPlanResponse,
  HardWordsResponse,
  Page,
  ReviewRequest,
  ReviewResponse,
  SrsStatsResponse,
  SrsTagStatusResponse,
  TodayProgressResponse,
} from './types'

export const srsApi = {
  /** `extra`: ôn thêm ngoài kế hoạch hôm nay - lấy mọi thẻ đến hạn. */
  /** `tagIds` ("1,2,3"): chỉ thẻ đến hạn của các bài đã chọn, không cắt theo kế hoạch hôm nay. */
  getDailyCards: (params: { page?: number; size?: number; extra?: boolean; tagIds?: string }) =>
    apiClient.get<Page<DailyCardResponse>>('/srs/daily-cards', { params }).then((r) => r.data),

  submitReview: (payload: ReviewRequest) =>
    apiClient.post<ReviewResponse>('/srs/review', payload).then((r) => r.data),

  /** Hoàn tác lần chấm thẻ gần nhất của một từ: thẻ về y như trước lần chấm (trong 30 phút, khi chưa trả lời lại từ đó). */
  undoReview: (kanjiId: number) => apiClient.post<void>(`/srs/cards/${kanjiId}/undo-review`).then((r) => r.data),

  getStats: () => apiClient.get<SrsStatsResponse>('/srs/stats').then((r) => r.data),

  getDailyPlan: () => apiClient.get<DailyPlanResponse>('/srs/daily-plan').then((r) => r.data),

  /** Hôm nay đã học gì: số thẻ đã chấm, các từ vừa ôn (gần nhất trước), số câu trắc nghiệm. */
  getToday: () => apiClient.get<TodayProgressResponse>('/srs/today').then((r) => r.data),

  getHardWords: () => apiClient.get<HardWordsResponse>('/srs/hard-words').then((r) => r.data),

  /** Để trống là xoá ghi chú. */
  saveNote: (vars: { kanjiId: number; note: string }) =>
    apiClient.put<void>(`/srs/cards/${vars.kanjiId}/note`, { note: vars.note }).then((r) => r.data),

  addCards: (kanjiIds: number[]) =>
    apiClient.post<AddSrsCardsResponse>('/srs/cards', { kanjiIds }).then((r) => r.data),

  /** Một hay nhiều bài: số từ, số từ đã có trong lịch ôn, số thẻ đã đến hạn. */
  getLessonsStatus: (tagIds: number[]) =>
    apiClient
      .get<SrsTagStatusResponse>('/srs/cards/status', { params: { tagIds: tagIds.join(',') } })
      .then((r) => r.data),
}
