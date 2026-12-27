import { useSearchParams } from 'react-router-dom'
import { JLPT_LEVELS, type JlptLevel } from '@/api/types'

/** Query string định danh một bài học (tag) - dùng chung cho trang danh sách, flashcard và trắc nghiệm. */
export function lessonQuery(tag: { id: number; name: string }) {
  return `tagId=${tag.id}&name=${encodeURIComponent(tag.name)}`
}

/** Query string của nhiều bài đã chọn (Học bài → Chọn nhiều bài), theo thứ tự bài. */
export function lessonsQuery(tagIds: number[]) {
  return `tagIds=${tagIds.join(',')}`
}

/** "1,2,x,3" -> [1, 2, 3]: bỏ giá trị lỗi và trùng. */
export function parseTagIds(value: string | null): number[] {
  const ids = (value ?? '')
    .split(',')
    .map(Number)
    .filter((id) => Number.isInteger(id) && id > 0)
  return [...new Set(ids)]
}

/**
 * Bài đang học: một bài (?tagId=5&name=N2-0027) hoặc nhiều bài đã chọn (?tagIds=1,2,3). {@code tagIds} luôn có ít nhất
 * một bài khi trang hợp lệ; {@code query} để chuyển sang thẻ / trắc nghiệm của cùng các bài.
 */
export function useLessonParams() {
  const [searchParams] = useSearchParams()
  const rawId = Number(searchParams.get('tagId'))
  const tagId = Number.isInteger(rawId) && rawId > 0 ? rawId : null
  const name = searchParams.get('name') ?? ''
  const chosen = parseTagIds(searchParams.get('tagIds'))
  if (chosen.length > 0) {
    return { tagId: null, tagIds: chosen, multi: true, name: '', query: lessonsQuery(chosen) }
  }
  return {
    tagId,
    tagIds: tagId ? [tagId] : [],
    multi: false,
    name,
    query: tagId ? lessonQuery({ id: tagId, name }) : '',
  }
}

/** Số câu cho trắc nghiệm tổng hợp cả cấp độ (backend chặn tối đa 50 câu mỗi lượt). */
export const LEVEL_QUIZ_SIZES = [10, 20, 30, 50] as const

/** Query string của trắc nghiệm tổng hợp: câu hỏi ngẫu nhiên từ toàn bộ từ vựng một cấp độ, không theo bài. */
export function levelQuizQuery(level: JlptLevel, size: number) {
  return `level=${level}&size=${size}`
}

export function useLevelQuizParams() {
  const [searchParams] = useSearchParams()
  const rawLevel = searchParams.get('level')
  const level = JLPT_LEVELS.find((l) => l === rawLevel) ?? null
  const rawSize = Number(searchParams.get('size'))
  const size = LEVEL_QUIZ_SIZES.find((s) => s === rawSize) ?? LEVEL_QUIZ_SIZES[0]
  return { level, size }
}
