import { useQuery } from '@tanstack/react-query'
import { kanjiApi } from '@/api/kanji'
import type { KanjiResponse } from '@/api/types'

/**
 * Từ của một bài, hay của nhiều bài đã chọn (mỗi từ một lần, xếp theo thứ tự bài rồi theo thứ tự trong kho) - dùng
 * chung cho trang danh sách và trang lật thẻ.
 */
export function useStudyWords(tagIds: number[], multi: boolean) {
  return useQuery({
    queryKey: ['study-vocab', tagIds.join(',')],
    queryFn: async () => {
      const page = await kanjiApi.search(
        multi ? { tagIds: tagIds.join(','), size: 2000 } : { tagId: tagIds[0], size: 500 },
      )
      return multi ? sortByLesson(page.content, tagIds) : page.content
    },
    enabled: tagIds.length > 0,
  })
}

/** Xếp từ theo bài đầu tiên (trong các bài đã chọn, theo thứ tự đã chọn) chứa từ đó. */
function sortByLesson(words: KanjiResponse[], tagIds: number[]) {
  const position = new Map(tagIds.map((id, i) => [id, i]))
  const firstLesson = (word: KanjiResponse) =>
    Math.min(...word.tags.map((tag) => position.get(tag.id) ?? Number.MAX_SAFE_INTEGER))
  return [...words].sort((a, b) => firstLesson(a) - firstLesson(b) || a.id - b.id)
}
