import type { QuizQuestionResponse } from '@/api/types'

/** Câu sai được hỏi lại sau chừng này câu khác (bốc trong khoảng) - hỏi lại ngay thì chỉ là nhớ tạm. */
export const RETRY_GAP_MIN = 3
export const RETRY_GAP_MAX = 5

/** Một câu trong lượt; `retry` = câu hỏi lại của một câu vừa sai. */
export interface QueuedQuestion {
  question: QuizQuestionResponse
  retry: boolean
}

/** Một câu hỏi lại: chèn vào vị trí `at` của hàng câu hỏi như lúc vừa sai. */
export interface Retry {
  at: number
  question: QuizQuestionResponse
}

/** Hàng câu hỏi của lượt: các câu gốc, rồi chèn lần lượt các câu hỏi lại vào đúng chỗ đã định lúc sai. */
export function buildQueue(questions: QuizQuestionResponse[], retries: Retry[]): QueuedQuestion[] {
  const queue: QueuedQuestion[] = questions.map((question) => ({ question, retry: false }))
  for (const { at, question } of retries) {
    queue.splice(at, 0, { question, retry: true })
  }
  return queue
}

/** Số câu khác chen giữa câu sai và câu hỏi lại: từ {@link RETRY_GAP_MIN} tới {@link RETRY_GAP_MAX}. */
export function randomGap(random: () => number = Math.random) {
  return RETRY_GAP_MIN + Math.floor(random() * (RETRY_GAP_MAX - RETRY_GAP_MIN + 1))
}

/**
 * Câu hỏi lại cho câu vừa sai ở vị trí `index` của hàng dài `queueLength`: sau `gap` câu khác (gần cuối lượt thì dồn
 * xuống cuối), đáp án đổi chỗ để không nhớ theo vị trí.
 */
export function retryOf(
  question: QuizQuestionResponse,
  index: number,
  queueLength: number,
  gap: number,
  random: () => number = Math.random,
): Retry {
  return { at: Math.min(index + 1 + gap, queueLength), question: withShuffledChoices(question, random) }
}

/** Cùng câu hỏi với các đáp án đổi chỗ (Fisher-Yates); câu gõ cách đọc không có đáp án để đổi. */
export function withShuffledChoices(
  question: QuizQuestionResponse,
  random: () => number = Math.random,
): QuizQuestionResponse {
  if (question.choices.length < 2) return question
  const order = question.choices.map((_, i) => i)
  for (let i = order.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1))
    ;[order[i], order[j]] = [order[j], order[i]]
  }
  return {
    ...question,
    choices: order.map((i) => question.choices[i]),
    correctIndex: order.indexOf(question.correctIndex),
  }
}
