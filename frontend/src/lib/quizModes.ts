import type { QuizMode } from '@/api/types'

const LAST_MODE_KEY = 'quiz.mode'

/** Các cách app chọn từ cho một lượt - hiện ở hộp bắt đầu và màn kết quả. */
export const QUIZ_MODES: { value: QuizMode; title: string; description: string }[] = [
  { value: 'adaptive', title: 'Cân bằng', description: 'Cứ 10 câu: 3 từ đang sửa, 5 từ mới, 2 từ ôn lại.' },
  { value: 'new', title: 'Học từ mới', description: 'Phần lớn là từ chưa gặp, lấy theo thứ tự bài (khoảng 7/10 câu).' },
  { value: 'fix', title: 'Sửa từ sai', description: 'Phần lớn là từ vừa sai, chưa nhớ lại đủ 3 ngày (khoảng 7/10 câu).' },
  { value: 'random', title: 'Ngẫu nhiên', description: 'Bốc đều mọi từ đã chọn, không ưu tiên nhóm nào.' },
]

/** Cách chọn từ từ tham số URL / bộ nhớ trình duyệt; không nhận ra thì là cân bằng. */
export function parseQuizMode(value: string | null): QuizMode {
  return value === 'new' || value === 'fix' || value === 'random' ? value : 'adaptive'
}

/** Cách chọn từ đã chọn lần trước - chỉ để chọn sẵn; trình duyệt chặn bộ nhớ thì coi như cân bằng. */
export function lastQuizMode(): QuizMode {
  try {
    return parseQuizMode(localStorage.getItem(LAST_MODE_KEY))
  } catch {
    return 'adaptive'
  }
}

export function rememberQuizMode(mode: QuizMode) {
  try {
    localStorage.setItem(LAST_MODE_KEY, mode)
  } catch {
    // Không lưu được thì lần sau chọn sẵn "Cân bằng" - không ảnh hưởng bài làm.
  }
}

/** Trắc nghiệm app tự chọn từ (theo bài, cấp độ) - không phải danh sách từ cố định hay từ khó. */
export function picksWordsByMode(path: string) {
  return !/[?&](kanjiIds|hardWords)=/.test(path)
}
