import { apiClient } from './client'
import type {
  KanjiRequest,
  KanjiResponse,
  MnemonicResponse,
  Page,
  VocabularyImportResult,
  WordSentence,
} from './types'

export const kanjiApi = {
  /** `tagIds` ("1,2,3"): từ của các bài đã chọn, mỗi từ một lần - bỏ qua các bộ lọc khác. */
  search: (params: { level?: string; keyword?: string; tagId?: number; tagIds?: string; page?: number; size?: number }) =>
    apiClient.get<Page<KanjiResponse>>('/kanji', { params }).then((r) => r.data),

  getById: (id: number) => apiClient.get<KanjiResponse>(`/kanji/${id}`).then((r) => r.data),

  /** Câu dùng từ này (câu ví dụ, rồi câu trong ngân hàng đề), tối đa 3 câu. */
  getSentences: (id: number) => apiClient.get<WordSentence[]>(`/kanji/${id}/sentences`).then((r) => r.data),

  create: (payload: KanjiRequest) => apiClient.post<KanjiResponse>('/kanji', payload).then((r) => r.data),

  update: (id: number, payload: KanjiRequest) =>
    apiClient.put<KanjiResponse>(`/kanji/${id}`, payload).then((r) => r.data),

  delete: (id: number) => apiClient.delete<void>(`/kanji/${id}`).then((r) => r.data),

  /** Mẹo nhớ có sẵn, hoặc nhờ AI sinh (lưu lại dùng chung cho mọi người). */
  getMnemonic: (id: number) => apiClient.post<MnemonicResponse>(`/kanji/${id}/mnemonic`).then((r) => r.data),

  /** Nhập từ vựng của một bài từ file JSON (chỉ quản trị); dryRun chỉ kiểm tra, chưa ghi gì. */
  importLesson: (lesson: unknown, dryRun: boolean) =>
    apiClient.post<VocabularyImportResult>('/kanji/import', lesson, { params: { dryRun } }).then((r) => r.data),
}
