import { JLPT_LEVELS, type JlptLevel, type TagResponse } from '@/api/types'

export interface LevelStyle {
  /** Nền đặc + viền đáy 3D (dùng cho ô số bài, nút cấp độ đang chọn). */
  solid: string
  soft: string
  text: string
  border: string
  bar: string
}

// Class Tailwind phải là chuỗi literal đầy đủ để trình biên dịch Tailwind quét được.
const STYLES = {
  primary: {
    solid: 'bg-primary border-primary-edge text-white',
    soft: 'bg-primary-soft',
    text: 'text-primary-dark',
    border: 'border-primary',
    bar: 'bg-primary',
  },
  secondary: {
    solid: 'bg-secondary border-secondary-edge text-white',
    soft: 'bg-secondary-soft',
    text: 'text-secondary-dark',
    border: 'border-secondary',
    bar: 'bg-secondary',
  },
  purple: {
    solid: 'bg-purple border-purple-edge text-white',
    soft: 'bg-purple-soft',
    text: 'text-purple-dark',
    border: 'border-purple',
    bar: 'bg-purple',
  },
  orange: {
    solid: 'bg-orange border-orange-edge text-white',
    soft: 'bg-orange-soft',
    text: 'text-orange-dark',
    border: 'border-orange',
    bar: 'bg-orange',
  },
  destructive: {
    solid: 'bg-destructive border-destructive-edge text-white',
    soft: 'bg-destructive-soft',
    text: 'text-destructive-dark',
    border: 'border-destructive',
    bar: 'bg-destructive',
  },
  neutral: {
    solid: 'bg-muted-foreground border-foreground text-white',
    soft: 'bg-muted',
    text: 'text-muted-foreground',
    border: 'border-border-strong',
    bar: 'bg-muted-foreground',
  },
} satisfies Record<string, LevelStyle>

export const LEVEL_META: Record<JlptLevel, { book: string | null; style: LevelStyle }> = {
  N5: { book: 'Minna no Nihongo I', style: STYLES.primary },
  N4: { book: 'Minna no Nihongo II', style: STYLES.secondary },
  N3: { book: 'Mimikara Oboeru N3', style: STYLES.purple },
  N2: { book: null, style: STYLES.orange },
  N1: { book: null, style: STYLES.destructive },
}

export const OTHER_STYLE = STYLES.neutral

export function levelStyle(level: string | null | undefined): LevelStyle {
  return level && level in LEVEL_META ? LEVEL_META[level as JlptLevel].style : STYLES.neutral
}

const TAG_PATTERN = /^(N[1-5])-(\d+)$/

/** Tag đặt tên theo quy ước "<cấp độ>-<số bài>", vd. "N3-01" -> { level: 'N3', lesson: 1 }. */
export function parseTagName(name: string): { level: JlptLevel | null; lesson: number | null } {
  const match = TAG_PATTERN.exec(name)
  if (!match) return { level: null, lesson: null }
  return { level: match[1] as JlptLevel, lesson: Number(match[2]) }
}

export function lessonTitle(tagName: string): string {
  const { lesson } = parseTagName(tagName)
  return lesson !== null ? `Bài ${lesson}` : tagName
}

export function lessonFullTitle(tagName: string): string {
  const { level, lesson } = parseTagName(tagName)
  return level && lesson !== null ? `${level} · Bài ${lesson}` : tagName
}

/** Gom tag theo cấp độ; tag không theo quy ước tên vào nhóm "OTHER". */
export function groupTagsByLevel(tags: TagResponse[]): Record<JlptLevel | 'OTHER', TagResponse[]> {
  const groups = Object.fromEntries([...JLPT_LEVELS, 'OTHER'].map((k) => [k, [] as TagResponse[]])) as Record<
    JlptLevel | 'OTHER',
    TagResponse[]
  >
  for (const tag of tags) {
    const { level } = parseTagName(tag.name)
    groups[level ?? 'OTHER'].push(tag)
  }
  for (const list of Object.values(groups)) {
    list.sort((a, b) => (parseTagName(a.name).lesson ?? 0) - (parseTagName(b.name).lesson ?? 0) || a.name.localeCompare(b.name))
  }
  return groups
}

/** Cấp độ có nhiều bài hơn chừng này (vd. N2 theo số từ Mimikara: mỗi số một bài) thì gom bài theo nhóm. */
export const LESSON_GROUP_THRESHOLD = 60
export const LESSON_GROUP_SIZE = 100

/** Gom bài theo số bài: 1-100, 101-200... (bài không có số vào nhóm cuối). */
export function chunkLessons(tags: TagResponse[], size = LESSON_GROUP_SIZE) {
  const chunks = new Map<number, TagResponse[]>()
  for (const tag of tags) {
    const { lesson } = parseTagName(tag.name)
    const key = lesson === null ? Number.MAX_SAFE_INTEGER : Math.floor((Math.max(lesson, 1) - 1) / size)
    chunks.set(key, [...(chunks.get(key) ?? []), tag])
  }
  return [...chunks.entries()]
    .sort(([a], [b]) => a - b)
    .map(([key, list]) => ({
      label: key === Number.MAX_SAFE_INTEGER ? 'Khác' : `Từ ${key * size + 1}–${(key + 1) * size}`,
      tags: list,
    }))
}


/** Số bài chọn cùng lúc tối đa (Chọn nhiều bài) - giống LessonSelection.MAX_LESSONS ở backend. */
export const MAX_CHOSEN_LESSONS = 100

/** Số bài của một tag theo quy ước tên; tag không theo quy ước xếp sau cùng. */
function lessonNumber(tag: TagResponse) {
  return parseTagName(tag.name).lesson ?? Number.MAX_SAFE_INTEGER
}

/** Các bài có số bài trong khoảng [from, to] (thứ tự bài). */
export function lessonsInRange(tags: TagResponse[], from: number, to: number) {
  const [low, high] = from <= to ? [from, to] : [to, from]
  return tags.filter((tag) => {
    const { lesson } = parseTagName(tag.name)
    return lesson !== null && lesson >= low && lesson <= high
  })
}

/** Id các bài đã chọn theo thứ tự bài (để xếp thẻ, tiêu đề, URL ổn định). */
export function sortLessonIds(tags: TagResponse[], tagIds: Iterable<number>) {
  const byId = new Map(tags.map((tag) => [tag.id, tag]))
  return [...tagIds].sort((a, b) => {
    const tagA = byId.get(a)
    const tagB = byId.get(b)
    return (tagA ? lessonNumber(tagA) : Number.MAX_SAFE_INTEGER) - (tagB ? lessonNumber(tagB) : Number.MAX_SAFE_INTEGER)
  })
}

/**
 * Tiêu đề của nhiều bài đã chọn: "Bài 1–20" (liền nhau), "Bài 1, 3, 7", hoặc "Bài 1, 3, 7, 9…" khi chọn rời nhiều bài;
 * kèm cấp độ nếu mọi bài cùng một cấp.
 */
export function chosenLessonsTitle(tags: TagResponse[], tagIds: number[]) {
  const byId = new Map(tags.map((tag) => [tag.id, tag]))
  const chosen = tagIds.map((id) => byId.get(id)).filter((tag): tag is TagResponse => tag !== undefined)
  const levels = new Set(chosen.map((tag) => parseTagName(tag.name).level))
  const level = levels.size === 1 ? [...levels][0] : null
  const numbers = chosen
    .map((tag) => parseTagName(tag.name).lesson)
    .filter((lesson): lesson is number => lesson !== null)
    .sort((a, b) => a - b)
  let title: string
  if (chosen.length === 0) {
    title = `${tagIds.length} bài`
  } else if (numbers.length < chosen.length) {
    title = chosen.slice(0, 3).map((tag) => tag.name).join(', ') + (chosen.length > 3 ? '…' : '')
  } else if (numbers.length === 1) {
    title = `Bài ${numbers[0]}`
  } else if (numbers.every((n, i) => i === 0 || n === numbers[i - 1] + 1)) {
    title = `Bài ${numbers[0]}–${numbers[numbers.length - 1]}`
  } else {
    title = numbers.length <= 5 ? `Bài ${numbers.join(', ')}` : `Bài ${numbers.slice(0, 4).join(', ')}…`
  }
  return { level, title, count: tagIds.length }
}
