import { useMutation, useQueryClient } from '@tanstack/react-query'
import { srsApi } from '@/api/srs'
import type { AddSrsCardsResponse } from '@/api/types'

/** Mỗi request thêm tối đa chừng này từ (giới hạn của POST /srs/cards). */
const MAX_WORDS_PER_REQUEST = 500

/** Thêm nhiều từ (vd. cả chục bài đã chọn) thành vài request, cộng dồn kết quả. */
async function addInChunks(kanjiIds: number[]): Promise<AddSrsCardsResponse> {
  let added = 0
  let alreadyInReview = 0
  for (let i = 0; i < kanjiIds.length; i += MAX_WORDS_PER_REQUEST) {
    const result = await srsApi.addCards(kanjiIds.slice(i, i + MAX_WORDS_PER_REQUEST))
    added += result.added
    alreadyInReview += result.alreadyInReview
  }
  return { added, alreadyInReview }
}

/** Đưa từ vào lịch ôn SRS, rồi làm mới mọi query ['srs', ...] (thẻ hôm nay, thống kê, trạng thái từng bài). */
export function useAddToReview() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: addInChunks,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['srs'] }),
  })
}

export function describeAddResult({ added, alreadyInReview }: AddSrsCardsResponse) {
  if (added === 0) return 'Các từ này đều đã có trong Ôn tập.'
  return `Đã thêm ${added} từ vào Ôn tập${alreadyInReview > 0 ? ` (${alreadyInReview} từ đã có sẵn)` : ''}.`
}
