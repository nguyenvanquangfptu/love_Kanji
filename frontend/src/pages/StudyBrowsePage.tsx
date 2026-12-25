import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { BookMarked, ChevronRight, ListChecks, Lock, ScrollText } from 'lucide-react'
import { tagApi } from '@/api/tags'
import { extractErrorMessage } from '@/api/client'
import { JLPT_LEVELS, type TagResponse } from '@/api/types'
import {
  LESSON_GROUP_THRESHOLD,
  LEVEL_META,
  OTHER_STYLE,
  chunkLessons,
  groupTagsByLevel,
  lessonTitle,
  parseTagName,
} from '@/lib/levels'
import { LEVEL_QUIZ_SIZES, lessonQuery, levelQuizQuery } from '@/lib/lesson'
import { cn } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { Card, CardButton } from '@/components/ui/card'
import { Alert } from '@/components/ui/alert'
import { PageSpinner } from '@/components/ui/spinner'
import { PageHeader } from '@/components/PageHeader'
import { SetGoalBanner } from '@/components/SetGoalBanner'
import { EmptyState } from '@/components/EmptyState'
import { LevelTabs, type LevelKey } from '@/components/LevelTabs'
import { useQuizStart } from '@/lib/quizStart'

const STORAGE_KEY = 'study:selected-level'

function readSavedLevel(): LevelKey | null {
  try {
    return localStorage.getItem(STORAGE_KEY) as LevelKey | null
  } catch {
    return null
  }
}

function saveLevel(level: LevelKey) {
  try {
    localStorage.setItem(STORAGE_KEY, level)
  } catch {
    // Không lưu được lựa chọn (chế độ ẩn danh...) - chỉ mất khả năng nhớ cấp độ lần sau.
  }
}

export function StudyBrowsePage() {
  const navigate = useNavigate()
  const quiz = useQuizStart()
  const [selected, setSelected] = useState<LevelKey | null>(readSavedLevel)

  const { data: tags, isLoading, isError, error } = useQuery({ queryKey: ['tags'], queryFn: tagApi.list })

  const groups = useMemo(() => groupTagsByLevel(tags ?? []), [tags])
  const levelKeys: LevelKey[] = groups.OTHER.length > 0 ? [...JLPT_LEVELS, 'OTHER'] : [...JLPT_LEVELS]
  const hasWords = (key: LevelKey) => groups[key].some((tag) => (tag.wordCount ?? 0) > 0)

  const activeLevel: LevelKey =
    selected && levelKeys.includes(selected)
      ? selected
      : (levelKeys.find(hasWords) ?? levelKeys.find((key) => groups[key].length > 0) ?? 'N5')

  function chooseLevel(level: LevelKey) {
    setSelected(level)
    saveLevel(level)
  }

  if (isLoading) return <PageSpinner />
  if (isError) return <Alert>{extractErrorMessage(error)}</Alert>

  const lessons = groups[activeLevel]
  const meta = activeLevel === 'OTHER' ? null : LEVEL_META[activeLevel]
  const style = meta?.style ?? OTHER_STYLE
  const readyCount = lessons.filter((tag) => (tag.wordCount ?? 0) > 0).length

  return (
    <div>
      {quiz.dialog}
      <PageHeader title="Học bài" subtitle="Chọn cấp độ, rồi chọn một bài để bắt đầu học." />
      <SetGoalBanner />

      <LevelTabs
        levels={levelKeys}
        active={activeLevel}
        onChange={chooseLevel}
        lessonCounts={Object.fromEntries(levelKeys.map((key) => [key, groups[key].length])) as Record<LevelKey, number>}
      />

      <div className={cn('mt-5 flex items-center gap-4 rounded-2xl p-4 sm:p-5', style.soft)}>
        <span
          className={cn(
            'flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl border-b-4 text-xl font-black',
            style.solid,
          )}
        >
          {activeLevel === 'OTHER' ? <BookMarked className="h-7 w-7" /> : activeLevel}
        </span>
        <div className="min-w-0">
          <p className={cn('text-xs font-extrabold uppercase tracking-wider', style.text)}>
            {meta?.book ?? (activeLevel === 'OTHER' ? 'Bộ từ tự tạo' : 'Chưa có giáo trình')}
          </p>
          <h2 className="text-xl font-black">{activeLevel === 'OTHER' ? 'Bộ từ khác' : `Từ vựng ${activeLevel}`}</h2>
          <p className="text-sm font-semibold text-muted-foreground">
            {lessons.length} bài · {readyCount} bài đã có từ vựng
          </p>
        </div>
      </div>

      {activeLevel !== 'OTHER' && readyCount > 0 && (
        <Card className="mt-3 flex flex-col gap-3 p-4 sm:flex-row sm:items-center">
          <div className="flex min-w-0 flex-1 items-center gap-3">
            <ListChecks className={cn('h-7 w-7 shrink-0', style.text)} strokeWidth={2.5} />
            <div className="min-w-0">
              <p className="font-extrabold">Trắc nghiệm tổng hợp {activeLevel}</p>
              <p className="text-sm font-semibold text-muted-foreground">
                Ưu tiên từ bạn hay sai, lấy từ cả {readyCount} bài
              </p>
            </div>
          </div>
          <div className="grid grid-cols-4 gap-2">
            {LEVEL_QUIZ_SIZES.map((size) => (
              <Button
                key={size}
                size="sm"
                variant="outline"
                onClick={() => quiz.start(`/study/quiz?${levelQuizQuery(activeLevel, size)}`)}
              >
                {size} câu
              </Button>
            ))}
          </div>
        </Card>
      )}

      {activeLevel !== 'OTHER' && (
        <Link
          to={`/grammar?level=${activeLevel}`}
          className="mt-3 flex items-center gap-3 rounded-2xl border-2 border-border bg-card p-4 transition-colors hover:bg-muted"
        >
          <ScrollText className="h-7 w-7 shrink-0 text-purple-dark" strokeWidth={2.5} />
          <span className="min-w-0 flex-1">
            <span className="block font-extrabold">Ngữ pháp {activeLevel}</span>
            <span className="block text-sm font-semibold text-muted-foreground">
              Xem mẫu câu theo bài, thêm vào ôn tập để ôn theo lịch
            </span>
          </span>
          <ChevronRight className="h-5 w-5 shrink-0 text-muted-foreground" />
        </Link>
      )}

      {lessons.length === 0 ? (
        <EmptyState
          icon={BookMarked}
          title={`Chưa có bài học ${activeLevel === 'OTHER' ? '' : activeLevel}`.trim()}
          description="Khi có từ vựng cho cấp độ này, các bài học sẽ xuất hiện ở đây."
        />
      ) : (
        <LessonList
          lessons={lessons}
          solidClass={style.solid}
          onOpen={(tag) => navigate(`/study/vocab?${lessonQuery(tag)}`)}
        />
      )}
    </div>
  )
}

/** Lưới các bài; cấp độ có rất nhiều bài nhỏ (N2 theo số từ) thì gom theo nhóm 100 bài, bấm mở từng nhóm. */
function LessonList({
  lessons,
  solidClass,
  onOpen,
}: {
  lessons: TagResponse[]
  solidClass: string
  onOpen: (tag: TagResponse) => void
}) {
  if (lessons.length <= LESSON_GROUP_THRESHOLD) {
    return <LessonGrid lessons={lessons} solidClass={solidClass} onOpen={onOpen} className="mt-5" />
  }
  return (
    <div className="mt-5 flex flex-col gap-3">
      {chunkLessons(lessons).map((chunk, i) => {
        const words = chunk.tags.reduce((sum, tag) => sum + (tag.wordCount ?? 0), 0)
        return (
          <details key={chunk.label} open={i === 0} className="group rounded-2xl border-2 border-border bg-card">
            <summary className="flex cursor-pointer list-none items-center gap-3 p-4 font-extrabold">
              <ChevronRight className="h-5 w-5 shrink-0 text-muted-foreground transition-transform group-open:rotate-90" />
              <span className="flex-1">{chunk.label}</span>
              <span className="text-sm font-bold text-muted-foreground">
                {chunk.tags.length} bài · {words} từ
              </span>
            </summary>
            <LessonGrid lessons={chunk.tags} solidClass={solidClass} onOpen={onOpen} className="px-4 pb-4" />
          </details>
        )
      })}
    </div>
  )
}

function LessonGrid({
  lessons,
  solidClass,
  onOpen,
  className,
}: {
  lessons: TagResponse[]
  solidClass: string
  onOpen: (tag: TagResponse) => void
  className?: string
}) {
  return (
    <div className={cn('grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4', className)}>
      {lessons.map((tag) => {
        const count = tag.wordCount ?? 0
        const empty = count === 0
        const { lesson } = parseTagName(tag.name)
        return (
          <CardButton
            key={tag.id}
            disabled={empty}
            onClick={() => onOpen(tag)}
            className="flex items-center gap-3 p-3 sm:p-4"
          >
            <span
              className={cn(
                'flex h-12 w-12 shrink-0 items-center justify-center rounded-xl border-b-4 text-lg font-black',
                empty ? 'border-border-strong bg-border text-muted-foreground' : solidClass,
              )}
            >
              {empty ? <Lock className="h-5 w-5" /> : (lesson ?? <BookMarked className="h-5 w-5" />)}
            </span>
            <span className="min-w-0">
              <span className="block truncate font-extrabold">{lessonTitle(tag.name)}</span>
              <span className="block text-xs font-bold text-muted-foreground">
                {empty ? 'Sắp có' : `${count} từ vựng`}
              </span>
            </span>
          </CardButton>
        )
      })}
    </div>
  )
}

