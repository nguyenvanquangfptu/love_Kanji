import { useState } from 'react'
import { Headphones, Keyboard, ListChecks, TextCursorInput } from 'lucide-react'
import { hasJapaneseVoice } from '@/lib/speech'
import { QUIZ_MODES } from '@/lib/quizModes'
import type { QuizAnswerKind, QuizMode } from '@/api/types'
import { cn } from '@/lib/utils'
import { Modal } from '@/components/ui/modal'

const KINDS: { value: QuizAnswerKind; title: string; description: string; icon: typeof ListChecks }[] = [
  {
    value: 'choice',
    title: 'Chọn đáp án',
    description: '4 lựa chọn: cách đọc, cách viết hoặc nghĩa của từ.',
    icon: ListChecks,
  },
  {
    value: 'typing',
    title: 'Gõ romaji',
    description: 'Hiện chữ Hán, bạn tự gõ cách đọc (vd. shusshin). Chỉ hỏi từ có chữ Hán.',
    icon: Keyboard,
  },
  {
    value: 'cloze',
    title: 'Điền vào câu',
    description: 'Câu ví dụ bị che mất một từ, chọn từ đúng để điền - như dạng 文脈規定 của đề JLPT.',
    icon: TextCursorInput,
  },
  {
    value: 'listening',
    title: 'Nghe',
    description: 'Nghe cách đọc (không thấy chữ), chọn nghĩa đúng. Nghe lại hoặc nghe chậm bao nhiêu lần cũng được.',
    icon: Headphones,
  },
]

/**
 * Hỏi kiểu trắc nghiệm trước khi bắt đầu: chọn đáp án, gõ romaji, điền vào câu hay nghe. Bấm một kiểu là bắt đầu luôn.
 * App tự chọn từ (theo bài, cấp độ) thì hỏi thêm cách chọn từ ở trên, chọn trước khi bấm kiểu.
 */
export function QuizStartDialog({
  open,
  preselected,
  preselectedMode,
  showModes,
  onChoose,
  onClose,
}: {
  open: boolean
  preselected: QuizAnswerKind
  preselectedMode: QuizMode
  /** Hiện phần chọn cách chọn từ - không có khi luyện danh sách từ cố định hay từ khó. */
  showModes: boolean
  onChoose: (kind: QuizAnswerKind, mode: QuizMode) => void
  onClose: () => void
}) {
  const [mode, setMode] = useState(preselectedMode)
  const modeDescription = QUIZ_MODES.find((option) => option.value === mode)?.description

  return (
    <Modal open={open} onClose={onClose} title="Chọn kiểu trắc nghiệm">
      <div className="flex flex-col gap-3 px-5 pb-5 pt-4 sm:px-6 sm:pb-6">
        {showModes && (
          <div className="pb-2">
            <p className="text-sm font-extrabold">Cách chọn từ</p>
            <div className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-4" role="radiogroup" aria-label="Cách chọn từ">
              {QUIZ_MODES.map((option) => (
                <button
                  key={option.value}
                  type="button"
                  role="radio"
                  aria-checked={option.value === mode}
                  onClick={() => setMode(option.value)}
                  className={cn(
                    'rounded-xl border-2 px-3 py-2 text-sm font-extrabold transition-colors',
                    option.value === mode
                      ? 'border-secondary bg-secondary-soft text-secondary-dark'
                      : 'border-border bg-card hover:bg-muted',
                  )}
                >
                  {option.title}
                </button>
              ))}
            </div>
            <p className="mt-2 text-sm font-semibold text-muted-foreground">{modeDescription}</p>
            <p className="mt-1 text-xs font-semibold text-muted-foreground">
              Câu sai được hỏi lại sau vài câu; mỗi từ sai hỏi tối đa 5 lần một ngày. Sai ở 3 ngày thì từ chuyển sang
              trang Từ khó để học cách khác.
            </p>
            <p className="mt-4 text-sm font-extrabold">Kiểu câu hỏi</p>
          </div>
        )}
        {KINDS.map(({ value, title, description, icon: Icon }) => {
          // Trình duyệt không có giọng đọc tiếng Nhật thì không nghe được - nói rõ thay vì để trống tiếng.
          const unavailable = value === 'listening' && !hasJapaneseVoice()
          return (
            <button
              key={value}
              type="button"
              disabled={unavailable}
              autoFocus={value === preselected && !unavailable}
              onClick={() => onChoose(value, mode)}
              className={cn(
                'flex items-start gap-4 rounded-2xl border-2 border-b-4 p-4 text-left transition-all hover:bg-muted active:translate-y-[2px] active:border-b-2 disabled:cursor-not-allowed disabled:opacity-60 disabled:hover:bg-card',
                value === preselected && !unavailable ? 'border-secondary bg-secondary-soft' : 'border-border bg-card',
              )}
            >
              <Icon className="mt-0.5 h-7 w-7 shrink-0 text-secondary-dark" strokeWidth={2.5} />
              <span>
                <span className="block font-extrabold">{title}</span>
                <span className="mt-0.5 block text-sm font-semibold text-muted-foreground">
                  {unavailable ? 'Trình duyệt này không có giọng đọc tiếng Nhật nên chưa luyện nghe được.' : description}
                </span>
              </span>
            </button>
          )
        })}
      </div>
    </Modal>
  )
}
