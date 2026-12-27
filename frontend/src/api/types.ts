export interface ApiErrorResponse {
  timestamp: string
  status: number
  error: string
  message: string
  path: string
  fieldErrors?: string[]
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresInSeconds: number
  /** Còn mật khẩu tạm do quản trị viên cấp: đưa người học tới trang đổi mật khẩu trước. */
  mustChangePassword: boolean
}

export interface RegisterRequest {
  username: string
  email: string
  password: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

/** Một tài khoản trên trang quản trị. */
export interface AdminUser {
  id: number
  username: string
  email: string
  role: string
  mustChangePassword: boolean
  createdAt: string
}

export interface CreateUserRequest {
  username: string
  email: string
}

/** Tài khoản vừa cấp; mật khẩu tạm chỉ có trong response này. */
export interface CreatedUser {
  user: AdminUser
  temporaryPassword: string
}

/** Trang kết quả kiểu Spring Data Page<T>. */
export interface Page<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
  first: boolean
  last: boolean
}

export interface TagResponse {
  id: number
  name: string
  /** Chỉ có khi lấy qua GET /tags. */
  wordCount?: number
}

export interface TagRequest {
  name: string
}

export interface KanjiResponse {
  id: number
  character: string
  hanViet: string
  /** Phiên âm hiragana của cả từ; null nếu từ không có chữ Hán. */
  reading: string | null
  strokeCount: number
  jlptLevel: string
  meaning: string
  /** Câu ví dụ dùng trong trắc nghiệm (do AI sinh hoặc admin sửa); null nếu chưa có. */
  exampleSentence: string | null
  /** Mẹo nhớ chung do AI sinh (dựa trên âm Hán Việt); null nếu chưa có. */
  mnemonic: string | null
  tags: TagResponse[]
}

export interface MnemonicResponse {
  mnemonic: string
}

export interface KanjiRequest {
  character: string
  hanViet: string
  reading: string
  /** Để trống: server tự tính theo bảng số nét từng chữ; chỉ cần khi từ có chữ chưa có số nét. */
  strokeCount: number | null
  jlptLevel: string
  meaning: string
  exampleSentence: string
  tagIds: number[]
}

export interface DailyCardResponse {
  srsId: number
  kanji: KanjiResponse
  repetitionCount: number
  easinessFactor: number
  reviewIntervalDays: number
  nextReviewAt: string
  lastReviewedAt: string | null
  lapseCount: number
  /** Quên đủ nhiều lần để thành từ khó. */
  hardWord: boolean
  /** Cách nhớ riêng người học tự ghi; null nếu chưa có. */
  personalNote: string | null
  /** Từ mới, chưa học lần nào. */
  newCard: boolean
  /** Số ngày tới lần ôn sau nếu chấm Quên, Khó, Nhớ, Dễ. */
  intervals: number[]
}

/** Kế hoạch ôn hôm nay - số thẻ ôn và từ mới vừa với thời gian ôn mỗi ngày. */
/** Những gì người học đã làm trong ngày học hôm nay (trang Học hôm nay). */
export interface TodayProgressResponse {
  /** Số lượt chấm thẻ ôn hôm nay. */
  cardsAnswered: number
  /** Các từ đã ôn bằng thẻ hôm nay, từ ôn gần nhất trước. */
  recentWords: number[]
  /** Số câu trắc nghiệm đã trả lời hôm nay. */
  quizAnswers: number
}

export interface DailyPlanResponse {
  dailyMinutes: number
  /** Đo từ nhịp ôn thật của người học (chưa đủ dữ liệu thì lấy mặc định). */
  secondsPerCard: number
  reviewCapacity: number
  /** Thẻ ôn đang đến hạn, không tính từ mới. */
  dueReviews: number
  reviewsToday: number
  newPerDay: number
  /** Số từ mới mỗi ngày người học muốn: tự đặt, cần để kịp ngày thi, hoặc mặc định. */
  newPerDayWanted: number
  newPerDaySource: 'DEFAULT' | 'CUSTOM' | 'EXAM'
  /** Số từ mới mỗi ngày đã bị giảm vì thời gian ôn không đủ cho lượng ôn sắp tới. */
  newPerDayLimitedByTime: boolean
  newLearnedToday: number
  /** Từ mới đã đưa vào Ôn tập mà chưa học. */
  newWaiting: number
  newToday: number
  estimatedMinutes: number
  goalSet: boolean
  targetLevel: JlptLevel | null
  /** Ngày dạng ISO (2026-12-06). */
  examDate: string | null
  /** Từ trong các bài từ N5 tới cấp mục tiêu mà bạn chưa học lần nào; null nếu chưa chọn cấp độ. */
  wordsToLearn: number | null
  /** Số từ mới học được trung bình mỗi ngày trong 2 tuần gần đây. */
  recentNewPerDay: number
  /** Ngày học xong mục tiêu nếu giữ nhịp 2 tuần gần đây; null nếu chưa có nhịp. */
  projectedFinish: string | null
  /** Kịp học xong trước ngày thi 2 tuần không; null nếu chưa đủ dữ liệu. */
  onTrack: boolean | null
  /** Bài nên thêm vào Ôn tập khi sắp hết từ mới. */
  nextLesson: { tagId: number; name: string; words: number } | null
}

/** Mục tiêu học. */
export interface LearningProfileResponse {
  configured: boolean
  targetLevel: JlptLevel | null
  examDate: string | null
  dailyMinutes: number
  /** null = để app tự tính. */
  newWordsPerDay: number | null
  scheduler: Scheduler
  /** Tỉ lệ nhớ mong muốn khi xếp lịch bằng FSRS (0.8 = 80%). */
  desiredRetention: number
  fsrs: FsrsParametersResponse
}

export type LearningProfileRequest = Omit<LearningProfileResponse, 'configured' | 'fsrs'>

/** Mô hình trí nhớ FSRS của người học: thông số chung hay đã tối ưu theo lịch sử ôn của chính họ. */
export interface FsrsParametersResponse {
  personalized: boolean
  optimizedAt: string | null
  /** Số từ đã học và ôn lại vào một ngày khác, theo mức chấm lần đầu Quên, Khó, Nhớ, Dễ. */
  firstReviews: number[]
  /** Một mức chấm cần chừng này từ mới tối ưu được. */
  minFirstReviews: number
  /** Số ngày còn nhớ 90% một từ mới, theo mức chấm lần đầu - đang dùng để xếp lịch. */
  initialStabilities: number[]
  /** Như trên với thông số chung của FSRS. */
  defaultInitialStabilities: number[]
}

/** Thuật toán xếp lịch ôn: SM-2 cổ điển hoặc mô hình trí nhớ FSRS. */
export type Scheduler = 'SM2' | 'FSRS'

/** Tiến bộ của người học, tính từ lịch sử trả lời. */
export interface ProgressResponse {
  /** 8 tuần gần nhất (thứ Hai đầu tuần), cũ trước. Tỉ lệ nhớ = remembered / reviews ở các lần ôn đúng hạn. */
  weeks: { weekStart: string; reviews: number; remembered: number }[]
  /** 14 ngày học gần nhất, cũ trước. */
  days: { day: string; reviews: number; newWords: number }[]
  /** Trắc nghiệm 30 ngày gần nhất theo hướng hỏi. */
  directions: { direction: QuizDirection; answers: number; correct: number }[]
  /** Những đáp án sai chọn nhiều lần nhất trong 90 ngày. */
  confusions: {
    kanjiId: number
    character: string
    reading: string | null
    meaning: string
    direction: QuizDirection
    chosenAnswer: string
    times: number
    /** Từ trong kho mà đáp án chọn nhầm thuộc về; null nếu không rõ (không có, hoặc nhiều từ cùng khớp). */
    chosenKanjiId: number | null
  }[]
  /**
   * 30 ngày gần nhất: lúc đến lượt ôn, FSRS đoán còn nhớ bao nhiêu (predicted) và thật sự nhớ được bao nhiêu (actual),
   * trên `reviews` lượt ôn; null nếu chưa đủ lượt ôn để so.
   */
  calibration: { reviews: number; predicted: number; actual: number } | null
  streak: StreakResponse
  /** 84 ngày học gần nhất (12 tuần), cũ trước, kể cả ngày không học: số lần trả lời mỗi ngày. */
  calendar: { day: string; answers: number }[]
}

/** Chuỗi ngày học liên tiếp; một ngày có học là có ít nhất một lần trả lời (ngày học bắt đầu 4 giờ sáng). */
export interface StreakResponse {
  /** Tới hôm nay; hôm nay chưa học thì tính tới hôm qua. */
  current: number
  longest: number
  studiedToday: boolean
}

/** 1 Quên, 2 Khó, 3 Nhớ, 4 Dễ. */
export type ReviewRating = 1 | 2 | 3 | 4

export interface ReviewRequest {
  kanjiId: number
  rating: ReviewRating
  /** Thời gian từ lúc hiện thẻ tới lúc lật thẻ (ms). */
  responseMs?: number
  /** Thẻ hỏi ngược (hiện nghĩa, tự nhớ ra từ). */
  reverse?: boolean
}

export interface ReviewResponse {
  kanjiId: number
  repetitionCount: number
  easinessFactor: number
  reviewIntervalDays: number
  nextReviewAt: string
}

export interface SrsStatsResponse {
  totalCardsStarted: number
  dueForReview: number
  stillLearning: number
  deeplyMemorized: number
  /** Số từ khó: từ cứng đầu và từ quên từ `HardWordsResponse.lapseThreshold` lần trở lên (như trang Từ khó). */
  hardWords: number
}

export interface HardWordsResponse {
  /** Quên từ chừng này lần trở lên là từ khó. */
  lapseThreshold: number
  /** Sai ở chừng này ngày khác nhau trong một đợt sửa thì thành từ cứng đầu. */
  stubbornMissedDays: number
  /** Từ cứng đầu trước (mới thành cứng đầu gần đây nhất trước), rồi từ quên nhiều lần nhất. */
  words: HardWord[]
}

export interface HardWord {
  kanji: KanjiResponse
  lapseCount: number
  /** Null nếu từ không còn trong Ôn tập. */
  nextReviewAt: string | null
  personalNote: string | null
  /** Từ cứng đầu: tạm không vào trắc nghiệm tự chọn từ, luyện riêng ở trang Từ khó. */
  stubborn: boolean
  /** Từ cứng đầu: số ngày đã sai kể từ đầu đợt sửa. */
  missedDays: number
  /** Từ cứng đầu: còn thiếu bấy nhiêu ngày nhớ (không sai lần nào trong ngày) để trở lại bình thường. */
  goodDaysNeeded: number
  /** Đáp án sai bạn chọn nhiều nhất khi được hỏi từ này; null nếu chưa từng chọn sai. */
  confusedWith: string | null
  confusedTimes: number
  /** Hướng hỏi lúc chọn nhầm - đáp án là nghĩa tiếng Việt hay chữ Nhật. */
  confusedDirection: QuizDirection | null
}

export interface AddSrsCardsResponse {
  added: number
  alreadyInReview: number
}

export interface SrsTagStatusResponse {
  totalWords: number
  inReview: number
  /** Số thẻ của bài (các bài) đã đến hạn ôn, kể cả từ mới vừa thêm. */
  dueNow: number
}

export interface StartExamRequest {
  jlptLevel: string
  questionCount: number
}

export interface ExamQuestionPublicResponse {
  id: number
  questionText: string
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  /** Câu ví dụ kiểu đề JLPT, gạch chân `highlight`; null nếu không có. */
  sentence: string | null
  highlight: string | null
  /** Dạng câu JLPT; null với câu chỉ dùng cho thi nhanh. */
  questionType: JlptQuestionType | null
  /** Câu điền vào chỗ trống 【blankNo】 của đoạn văn passageId (文章の文法); null với câu đứng riêng. */
  passageId: number | null
  blankNo: number | null
}

/**
 * Đoạn văn trong bài thi. Ngữ pháp (文章の文法): chỗ trống đánh dấu 【1】【2】... theo blankNo của câu hỏi. Đọc hiểu:
 * bài đọc, gạch chân 〔下線〕...〔/下線〕, bảng viết thành các dòng | ô | ô |; blankNo là thứ tự câu trong bài.
 */
export interface ExamPassage {
  id: number
  section: ExamSectionName
  title: string | null
  content: string
}

/** Các phần của đề JLPT (chưa có Nghe hiểu). */
export type ExamSectionName = 'VOCABULARY' | 'GRAMMAR' | 'READING'

/** Dạng câu (大問) trong đề JLPT. */
export type JlptQuestionType =
  | 'KANJI_READING'
  | 'ORTHOGRAPHY'
  | 'CONTEXT'
  | 'PARAPHRASE'
  | 'USAGE'
  | 'GRAMMAR_FORM'
  | 'SENTENCE_ORDER'
  | 'TEXT_GRAMMAR'
  | 'READING_SHORT'
  | 'READING_MID'
  | 'READING_LONG'
  | 'INFO_SEARCH'

/** Một 問題 của phần đề JLPT đang làm: câu hỏi của bài xếp liền nhau theo thứ tự các 問題. */
export interface ExamMondai {
  /** Số thứ tự trong đề thật (問題1, 問題2...). */
  number: number
  type: JlptQuestionType
  questionCount: number
  /** Số câu của dạng này trong đề thật - lớn hơn questionCount khi ngân hàng câu hỏi chưa đủ. */
  plannedCount: number
}

export interface StartExamResponse {
  attemptId: number
  jlptLevel: string
  questions: ExamQuestionPublicResponse[]
  remainingSeconds: number
  startedAt: string
  /** Buổi làm đề JLPT và phần đang làm; null với thi nhanh. */
  sittingId: number | null
  section: ExamSectionName | null
  mondai: ExamMondai[] | null
  /** Số trong đề thật của câu đầu tiên (Đọc hiểu N3: 24); 1 với phần đánh số từ đầu và thi nhanh. */
  firstQuestionNumber: number
  /** Đoạn văn của các câu 文章の文法 và bài đọc trong bài. */
  passages: ExamPassage[] | null
}

export interface StartJlptExamRequest {
  jlptLevel: string
  sections: ExamSectionName[]
  /** Chỉ lấy câu của nguồn này (vd. IMPORTED - các đề tự soạn); bỏ trống = mọi câu đã duyệt. */
  source?: ExamQuestionSource
  /** Thời gian tự đặt (5-120 phút) của từng phần; phần không có ở đây theo giờ đề thật. */
  minutes?: Partial<Record<ExamSectionName, number>>
}

/** Cấu trúc đề JLPT của một cấp độ và số câu hỏi hiện có. */
export interface JlptLevelResponse {
  jlptLevel: string
  sections: {
    name: ExamSectionName
    /** Số câu và thời gian của đề thật. */
    plannedQuestions: number
    plannedMinutes: number
    /** Đề ghép được lúc này (dạng chưa đủ câu thì ít câu hơn, thời gian giảm theo tỉ lệ); 0 câu = chưa làm được. */
    questionCount: number
    minutes: number
    /** Phần chỉ làm được khi đủ mọi câu của đề thật (Đọc hiểu) mà ngân hàng chưa đủ. */
    locked: boolean
    /** available: dạng lấy theo bài thì chỉ tính câu của các bài trọn vẹn. */
    mondai: { number: number; type: JlptQuestionType; plannedCount: number; available: number }[]
  }[]
}

export type ExamSittingStatus = 'IN_PROGRESS' | 'COMPLETED' | 'ABANDONED'

/** Một buổi làm đề JLPT: các phần đã chọn (theo thứ tự làm bài) và kết quả từng phần. */
export interface ExamSittingResponse {
  sittingId: number
  jlptLevel: string
  status: ExamSittingStatus
  startedAt: string
  finishedAt: string | null
  /** Nguồn câu đã chọn (IMPORTED = các đề tự soạn); null = mọi câu đã duyệt. */
  questionSource: ExamQuestionSource | null
  /** Có phần làm với thời gian tự đặt: buổi thi không được tính vào bảng xếp hạng. */
  customTime: boolean
  sections: {
    name: ExamSectionName
    /** null = chưa làm. */
    attemptId: number | null
    status: ExamAttemptStatus | null
    totalScore: number | null
    /** null khi chưa chốt điểm. */
    totalQuestions: number | null
    timeSpentSeconds: number | null
    durationSeconds: number | null
  }[]
  /** Phần làm tiếp theo; null khi đang làm dở một phần, đã làm hết hoặc buổi thi đã kết thúc. */
  nextSection: ExamSectionName | null
  /** Điểm ước tính môn Kiến thức ngôn ngữ (Từ vựng + Ngữ pháp) thang 0-60; null khi chưa phần nào xong. */
  estimatedScore: number | null
  /** Điểm ước tính môn Đọc hiểu thang 0-60; null khi chưa làm xong phần Đọc hiểu. */
  readingEstimatedScore: number | null
}

export interface SaveAnswerRequest {
  questionId: number
  selectedOption: 'A' | 'B' | 'C' | 'D' | ''
}

export interface ExamSessionResponse {
  attemptId: number
  remainingSeconds: number
  answers: Record<number, string>
  sittingId: number | null
  section: ExamSectionName | null
}

export type ExamAttemptStatus = 'IN_PROGRESS' | 'COMPLETED' | 'TIMEOUT'

export interface ExamResultResponse {
  attemptId: number
  status: ExamAttemptStatus
  totalScore: number
  timeSpentSeconds: number
  submittedAt: string
  /** Buổi làm đề JLPT của lượt thi này; null với thi nhanh. */
  sittingId: number | null
}

/** Một từ tìm được. */
export interface SearchResult {
  id: number
  character: string
  reading: string | null
  hanViet: string
  meaning: string
  jlptLevel: string
  /** Tên các bài có từ này (vd. N5-01). */
  lessons: string[]
  /** Đã có trong lịch ôn của bạn. */
  inReview: boolean
}

/** Một chữ Hán của một từ, kèm âm Hán Việt của chữ đó trong từ ấy (勉強: 勉 MIỄN, 強 CƯỜNG). */
export interface WordCharacter {
  character: string
  hanViet: string
}

/** Một từ trong kho có chứa chữ đang xem. */
export interface CharacterWord {
  id: number
  character: string
  reading: string | null
  /** Âm Hán Việt của cả từ. */
  hanViet: string
  meaning: string
  jlptLevel: string
  /** Đã có trong lịch ôn của bạn. */
  inReview: boolean
}

/** Một chữ Hán và các từ chứa nó, gom theo âm Hán Việt của chữ trong từng từ (âm có nhiều từ đứng trước). */
export interface CharacterDetail {
  character: string
  readings: { hanViet: string; words: CharacterWord[] }[]
}

export interface CharacterRebuildReport {
  /** Chỉ thử: chưa ghi gì. */
  dryRun: boolean
  words: number
  split: number
  kanaOnly: number
  /** Số từ có chữ thành phần khác với đang lưu (đã ghi, hoặc sẽ ghi nếu chạy thật). */
  changed: number
  /** Từ có chữ Hán mà không tách được: cần sửa cột Hán Việt. */
  skipped: { id: number; character: string; hanViet: string; reason: 'NO_HAN_VIET' | 'COUNT_MISMATCH' | 'NOT_A_SYLLABLE' }[]
}

/** Một từ trong báo cáo chất lượng kho từ. */
export interface QualityWordRef {
  id: number
  character: string
  hanViet: string
}

/** Các chỗ cần sửa trong kho từ vựng (chỉ quản trị). */
export interface VocabularyQualityReport {
  words: number
  /** Từ có số nét khác tổng số nét các chữ (bảng số nét). */
  strokeMismatches: { id: number; character: string; stored: number; computed: number }[]
  /** Chữ Hán chưa có số nét: từ chứa chúng không tự tính được. */
  unknownCharacters: string[]
  /** Chữ Hán được ghi nhiều âm Hán Việt; âm ít từ dùng nhất đứng đầu. */
  hanVietConflicts: { character: string; variants: { hanViet: string; words: QualityWordRef[] }[] }[]
  missingHanViet: QualityWordRef[]
  /** Từ trong bài học còn thiếu câu ví dụ theo cấp độ; inReview = đang có người học ôn (được viết câu trước). */
  missingSentences: { level: string; missing: number; inReview: number }[]
}

/** Kết quả gắn lại câu từ vựng với kho từ (POST /admin/exam-questions/relink-words). */
export interface WordRelinkResult {
  dryRun: boolean
  /** Số câu từ vựng chưa gắn từ trước lượt này. */
  checked: number
  /** Số câu gắn được (khi chạy thử: sẽ gắn được). */
  linked: number
  /** Số cách viết khác nhau vẫn chưa có trong kho. */
  missingWords: number
  /** Các cách viết đó, câu hỏi nhiều nhất trước (tối đa 30). */
  missing: { written: string; questions: number }[]
  /** Số câu (trong linked) gắn nhờ suy ra dạng từ điển / cách đọc. */
  inferredQuestions: number
  /** Các cách gắn suy ra (怒って → 「怒る」), câu nhiều nhất trước - xem lại trước khi ghi. */
  inferred: { written: string; words: string; questions: number }[]
}

export interface StrokeFixResult {
  dryRun: boolean
  changed: number
}

/** Một lượt AI viết câu ví dụ cho từ còn thiếu câu. */
export interface ExampleSentenceResult {
  requests: number
  saved: number
  stillMissing: number
  /** Lý do dừng sớm (chưa cấu hình AI, hết hạn mức...); null nếu chạy đủ. */
  stopped: string | null
}

/** Kết quả nhập một bài từ vựng; có lỗi thì không ghi gì. */
export interface VocabularyImportResult {
  lesson: string
  dryRun: boolean
  imported: boolean
  /** Số từ mới thêm vào kho (hoặc sẽ thêm). */
  created: number
  /** Số từ đã có trong kho được gắn thêm vào bài. */
  linked: number
  /** Số từ đã nằm trong bài từ trước, bỏ qua. */
  alreadyInLesson: number
  errors: string[]
  warnings: string[]
}

/** Một đoạn của câu tiếng Nhật đã chia để hiện furigana; ghép `text` các đoạn theo thứ tự ra lại đúng câu. */
/** Một câu có dùng từ đang học, hiện ở mặt sau thẻ ôn. */
export interface WordSentence {
  sentence: string
  /** Câu chia đoạn kèm furigana; đoạn `target` là chỗ có từ đó (kể cả khi đã chia). */
  segments: RubySegment[] | null
  /** EXAMPLE: câu ví dụ của từ; EXAM: câu trong ngân hàng đề có hỏi từ đó. */
  source: 'EXAMPLE' | 'EXAM'
}

export interface RubySegment {
  text: string
  /** Furigana (hiragana) đặt trên `text`; null nếu đoạn không có chữ Hán hoặc không được hiện cách đọc. */
  ruby: string | null
  /** Thuộc lần xuất hiện đầu tiên của từ được hỏi: gạch chân. */
  target: boolean
}

export interface QuestionReviewItem {
  questionId: number
  questionText: string
  sentence: string | null
  /** `sentence` chia đoạn kèm furigana; null nếu không có câu. */
  sentenceRuby: RubySegment[] | null
  highlight: string | null
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  correctOption: string
  selectedOption: string | null
  correct: boolean
  explanation: string | null
  /** Kỹ năng câu hỏi kiểm tra; null nếu chưa phân loại. */
  skill: QuizDirection | null
  questionType: JlptQuestionType | null
  passageId: number | null
  blankNo: number | null
  /** Các điểm ngữ pháp câu này kiểm tra; rỗng với câu từ vựng. */
  grammarPoints: GrammarPointBrief[]
  /** Người học đang xem đã báo lỗi câu này. */
  reported: boolean
}

/** Điểm ngữ pháp người học xem kèm câu hỏi: mẫu, nghĩa, cách nối và giải thích. */
export interface GrammarPointBrief {
  id: number
  pattern: string
  meaningVi: string
  connection: string | null
  /** Giải thích và các dòng "Ví dụ: ..." cách nhau bằng xuống dòng; null nếu chưa có. */
  explanationVi: string | null
}

/** Một điểm ngữ pháp người học hay làm sai trong các đề JLPT gần đây. */
export interface WeakGrammarPoint extends GrammarPointBrief {
  /** Số câu làm sai / số câu đã trả lời (không tính câu bỏ trống). */
  wrong: number
  answered: number
}

/** Một câu luyện lại điểm ngữ pháp, kèm đáp án để chấm ngay. */
export interface PracticeQuestion {
  id: number
  questionType: JlptQuestionType
  questionText: string
  sentence: string | null
  /** `sentence` chia đoạn kèm furigana; null nếu không có câu. */
  sentenceRuby: RubySegment[] | null
  highlight: string | null
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  correctOption: 'A' | 'B' | 'C' | 'D'
  explanation: string | null
  grammarPoints: GrammarPointBrief[]
}

export interface ExamReviewResponse {
  attemptId: number
  jlptLevel: string
  status: ExamAttemptStatus
  totalScore: number
  totalQuestions: number
  timeSpentSeconds: number
  questions: QuestionReviewItem[]
  /** Điểm theo kỹ năng (đọc, viết, nghĩa); kỹ năng không có câu nào trong bài thì không có. */
  skills: { skill: QuizDirection; correct: number; total: number }[]
  /** Từ vựng của các câu làm sai (không tính câu bỏ trống), theo thứ tự câu hỏi. */
  wrongWords: { kanjiId: number; character: string; reading: string | null; meaning: string }[]
  /** Từ của câu sai đã được đưa vào Ôn tập (bài thi trước khi có tính năng này thì chưa). */
  addedToReview: boolean
  /** Buổi làm đề JLPT và phần của lượt thi này; null với thi nhanh. */
  sittingId: number | null
  section: ExamSectionName | null
  /** Điểm theo từng 問題 của phần đề JLPT, theo thứ tự trong đề; rỗng với thi nhanh. */
  mondai: { number: number; type: JlptQuestionType; correct: number; total: number }[]
  /** Số trong đề thật của câu đầu tiên (Đọc hiểu N3: 24). */
  firstQuestionNumber: number
  /** Đoạn văn của các câu 文章の文法 và bài đọc trong bài. */
  passages: ExamPassage[]
}

export interface LeaderboardEntryResponse {
  rank: number
  userId: number
  username: string
  score: number
}

/** Một dòng của bảng xếp hạng đề JLPT (buổi thi làm đủ các phần tốt nhất của người học). */
export interface JlptLeaderboardEntry {
  /** null khi người học chưa có buổi thi trọn vẹn nào ở cấp độ này. */
  rank: number | null
  userId: number
  username: string | null
  /** Điểm ước tính thang 0-60. */
  estimatedScore: number | null
  correct: number | null
  total: number | null
  timeSpentSeconds: number | null
}

export interface MyRankResponse {
  userId: number
  rank: number | null
  score: number | null
}

export const JLPT_LEVELS = ['N5', 'N4', 'N3', 'N2', 'N1'] as const
export type JlptLevel = (typeof JLPT_LEVELS)[number]

/** TYPE_READING: cho chữ Hán, người học tự gõ cách đọc (chỉ có ở phần học, không có câu thi). */
export type QuizDirection =
  | 'KANJI_TO_READING'
  | 'READING_TO_KANJI'
  | 'MEANING'
  | 'TYPE_READING'
  | 'RECALL_WORD'
  | 'CLOZE'
  | 'LISTENING'

/**
 * Cách app chọn từ cho một lượt: adaptive = cân bằng (mặc định: 30% từ đang sửa, 50% từ mới, 20% ôn lại); new = học từ
 * mới (15/70/15); fix = sửa từ sai (70/15/15); random = chọn đều trong cả bài.
 */
export type QuizMode = 'adaptive' | 'new' | 'fix' | 'random'

/** Vì sao từ được chọn: đang sửa (sai gần đây), từ mới (chưa từng trả lời), ôn lại (đã gặp). */
export type QuizWordGroup = 'FIXING' | 'NEW' | 'REVIEW'

/** choice: chọn 1 trong 4 đáp án (mặc định); typing: hiện chữ Hán, tự gõ cách đọc. */
/** choice: 4 đáp án; typing: gõ cách đọc; cloze: chọn từ điền vào câu ví dụ; listening: nghe rồi chọn nghĩa. */
export type QuizAnswerKind = 'choice' | 'typing' | 'cloze' | 'listening'

export interface QuizQuestionResponse {
  kanjiId: number
  direction: QuizDirection
  /** Từ cần hỏi: dạng Kanji, hoặc hiragana nếu direction = READING_TO_KANJI. Câu gõ: kèm đuôi (見る). */
  prompt: string
  /** Câu ví dụ kiểu đề JLPT có chứa nguyên văn `prompt` (cần gạch chân); null nếu chưa có. */
  sentence: string | null
  /** `sentence` chia đoạn kèm furigana; câu hỏi cách đọc không có furigana của từ được hỏi. Null nếu chưa có câu. */
  sentenceRuby: RubySegment[] | null
  /** Rỗng với câu gõ cách đọc. */
  choices: string[]
  /** -1 với câu gõ cách đọc. */
  correctIndex: number
  character: string
  /** Null với câu gõ cách đọc: cách đọc là đáp án, chỉ có trong kết quả chấm. */
  reading: string | null
  /** Null với câu gõ cách đọc cho tới khi chấm. */
  meaning: string | null
  /** Đáp án sai bạn từng chọn nhiều nhất cho từ này (theo hướng hỏi này), có trong `choices`; null nếu chưa từng nhầm. */
  personalTrap: string | null
  personalTrapCount: number
  /** Khi `personalTrap` là cách viết của một từ có thật: cách đọc và nghĩa của từ đó. */
  personalTrapReading: string | null
  personalTrapMeaning: string | null
  /** Vì sao từ được chọn (chế độ tự chọn từ); null khi chọn ngẫu nhiên hoặc theo danh sách bạn chọn. */
  group: QuizWordGroup | null
  /** Sai câu này thì được hỏi lại một lần trong lượt (từ chưa gần tới 5 lần trả lời hôm nay). */
  retryAllowed: boolean
}

export interface QuizAnswerRequest {
  kanjiId: number
  direction: QuizDirection
  /** Câu gõ cách đọc: chuỗi người học gõ (romaji hoặc kana). */
  chosenAnswer?: string
  /** Câu gõ cách đọc: bấm "Không nhớ" - tính là sai. */
  gaveUp?: boolean
  /** Thời gian từ lúc hiện câu hỏi tới lúc chọn đáp án (ms). */
  responseMs?: number
}

/** Lỗi gõ cách đọc hay gặp khi gõ gần đúng. */
export type ReadingMistake = 'LONG_VOWEL' | 'SOKUON' | 'DAKUTEN' | 'SMALL_KANA' | 'N_BEFORE_VOWEL'

export interface QuizAnswerResponse {
  correct: boolean
  /** Từ có nằm trong lịch ôn không - từ làm sai luôn được đưa vào. */
  inReview: boolean
  nextReviewAt: string | null
  /** Câu gõ cách đọc: cách đọc đúng, kana server hiểu từ chuỗi đã gõ, loại lỗi khi gõ gần đúng, nghĩa. */
  correctAnswer: string | null
  typedKana: string | null
  mistake: ReadingMistake | null
  meaning: string | null
}

/** Một điểm ngữ pháp (〜てから...) của một cấp độ. */
export interface GrammarPoint {
  id: number
  jlptLevel: string
  /** Bài trong giáo trình (N4-26...); null = không theo bài. */
  lesson: string | null
  pattern: string
  /** Cách nối: Vて + から. */
  connection: string | null
  meaningVi: string
  explanationVi: string | null
  /** Số câu thi gắn với điểm này: đã duyệt và đang chờ duyệt. */
  approvedQuestions: number
  draftQuestions: number
}

export interface GrammarPointRequest {
  jlptLevel: string
  lesson: string
  pattern: string
  connection: string
  meaningVi: string
  explanationVi: string
}

/** Kết quả nhập CSV: số điểm mới / được cập nhật / giữ nguyên, và các dòng bị bỏ qua kèm lý do. */
export interface GrammarImportResult {
  created: number
  updated: number
  unchanged: number
  errors: string[]
}

/** Trạng thái duyệt của câu thi: chỉ câu APPROVED được lấy vào đề. */
export type ExamQuestionStatus = 'DRAFT' | 'APPROVED' | 'REJECTED' | 'RETIRED'

/** Cảnh báo của bước kiểm tra tự động cho người duyệt. */
export type ExamQuestionFlag = 'AMBIGUOUS' | 'WRONG_ANSWER' | 'ABOVE_LEVEL' | 'REPORTED' | 'STATS'

/** Lý do người học báo lỗi một câu hỏi. */
export type QuestionReportReason = 'WRONG_ANSWER' | 'AMBIGUOUS' | 'UNCLEAR' | 'OTHER'

/** Một câu thi trên trang duyệt (có đáp án đúng). */
/** Câu chờ duyệt khớp bộ lọc của "duyệt tất cả", đếm theo nguồn (IMPORTED, AI...) và mã đề (nhiều câu nhất trước). */
export interface PendingSummary {
  total: number
  bySource: Partial<Record<string, number>>
  byTest: { test: string; count: number }[]
}

export interface AdminExamQuestion {
  id: number
  jlptLevel: string
  questionType: JlptQuestionType
  skill: QuizDirection | null
  status: ExamQuestionStatus
  flag: ExamQuestionFlag | null
  reviewNote: string | null
  reviewedAt: string | null
  source: ExamQuestionSource
  /** Câu nào của đề tự soạn (vd. N3-05/NP/15) với câu nhập từ file đề; null với nguồn khác. */
  sourceRef: string | null
  questionText: string
  sentence: string | null
  highlight: string | null
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  correctOption: 'A' | 'B' | 'C' | 'D'
  explanation: string | null
  passageId: number | null
  blankNo: number | null
  words: { id: number; character: string; reading: string | null }[]
  grammarPoints: { id: number; pattern: string }[]
  /** Báo lỗi của người học đang chờ xem, cũ nhất trước. */
  reports: { reason: QuestionReportReason; note: string | null; createdAt: string }[]
  /** Thống kê từ kết quả thi thật (lần phân tích gần nhất); null nếu chưa đủ lượt làm. */
  stats: { responses: number; correctRate: number; discrimination: number | null; computedAt: string } | null
}

export interface AdminExamQuestionRequest {
  questionText: string
  sentence: string
  highlight: string
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  correctOption: 'A' | 'B' | 'C' | 'D'
  explanation: string
}

/** Ngân hàng câu đề JLPT của một cấp độ theo từng dạng câu. */
export interface QuestionBankStats {
  jlptLevel: string
  types: {
    section: ExamSectionName
    type: JlptQuestionType
    perExam: number
    approved: number
    draft: number
    rejected: number
    retired: number
    /** Số đề đủ câu đã duyệt. */
    exams: number
  }[]
}

/** Kết quả duyệt một lượt nhiều câu: số câu đã duyệt, và các câu bỏ qua kèm lý do. */
export interface BulkApprovalResult {
  approved: number
  /** Các câu / đoạn không duyệt kèm lý do (duyệt theo bộ lọc thì chỉ vài mục đầu). */
  skipped: { id: number; reason: string }[]
  /** Tổng số không duyệt được; có thể nhiều hơn {@code skipped}. */
  skippedTotal: number
}

/** Kết quả một lần nhờ AI viết nháp: số câu vào hàng chờ duyệt (trong đó có cảnh báo), bị loại, không đọc được. */
export interface QuestionDraftResult {
  drafted: number
  flagged: number
  rejected: number
  unreadable: number
}

/** Kết quả nhờ AI viết một đoạn văn 文章の文法: chờ duyệt, hoặc bị loại vì sai cấu trúc (lý do ở ghi chú của đoạn). */
/** Nguồn của câu thi: soạn tay, sinh từ kho từ, AI viết nháp, hay nhập từ file đề tự soạn. */
export type ExamQuestionSource = 'MANUAL' | 'GENERATED' | 'AI' | 'IMPORTED'

/** Kết quả nhập một đề tự soạn; có lỗi thì không ghi gì, chạy thử (dryRun) thì chỉ kiểm tra. */
export interface ExamImportResult {
  /** Mã đề; null khi nhập một bài đọc lẻ không ghi mã. */
  testCode: string | null
  dryRun: boolean
  imported: boolean
  /** Số câu đã ghi, hoặc sẽ ghi khi chạy thử. */
  questions: number
  passages: number
  /** Số câu đã có từ lần nhập trước, được bỏ qua. */
  alreadyImported: number
  errors: string[]
  warnings: string[]
}

export interface PassageDraftResult {
  passageId: number
  status: 'DRAFT' | 'REJECTED'
  flag: ExamQuestionFlag | null
  /** Số câu hỏi (chỗ trống) đọc được. */
  questions: number
}

/** Một đoạn văn (文章の文法 hoặc bài đọc) trên trang duyệt, kèm các câu hỏi theo thứ tự chỗ trống / thứ tự câu. */
export interface AdminExamPassage {
  id: number
  jlptLevel: string
  section: ExamSectionName
  title: string | null
  content: string
  status: ExamQuestionStatus
  source: ExamQuestionSource
  /** Đoạn văn nào của đề tự soạn (vd. N3-05/NP/19-23); null với nguồn khác. */
  sourceRef: string | null
  flag: ExamQuestionFlag | null
  reviewNote: string | null
  reviewedAt: string | null
  questions: AdminExamQuestion[]
}

/** Một điểm ngữ pháp trong danh sách cho người học, kèm trạng thái ôn của chính người đó. */
export interface GrammarPointStatus extends GrammarPointBrief {
  /** Bài trong giáo trình (N5-01...); null = không theo bài (N3). */
  lesson: string | null
  inReview: boolean
  /** null nếu chưa có trong lịch ôn. */
  nextReviewAt: string | null
}

/** Câu hỏi để ôn một điểm ngữ pháp - không kèm đáp án: server chấm. */
export interface GrammarQuestion {
  id: number
  questionType: JlptQuestionType
  questionText: string
  sentence: string | null
  sentenceRuby: RubySegment[] | null
  highlight: string | null
  optionA: string
  optionB: string
  optionC: string
  optionD: string
}

/** Một thẻ ngữ pháp trong phiên ôn hôm nay. */
export interface GrammarCard {
  grammarPointId: number
  jlptLevel: JlptLevel
  lesson: string | null
  pattern: string
  connection: string | null
  meaningVi: string
  explanationVi: string | null
  newCard: boolean
  /** Số ngày tới lần ôn sau nếu chấm Quên, Khó, Nhớ, Dễ. */
  intervals: number[]
  /** null nếu điểm chưa có câu đã duyệt - ôn bằng thẻ lật. */
  question: GrammarQuestion | null
}

export interface GrammarSession {
  cards: GrammarCard[]
  /** Số điểm đã đến hạn (có thể nhiều hơn số thẻ trong phiên). */
  dueCount: number
  newLeftToday: number
  /** Số điểm đã thêm mà chưa học lần nào. */
  newWaiting: number
}

/** Trả lời câu hỏi (questionId + chosenOption) hoặc tự chấm thẻ lật (rating). */
export interface GrammarReviewRequest {
  grammarPointId: number
  questionId?: number
  chosenOption?: 'A' | 'B' | 'C' | 'D'
  rating?: ReviewRating
  responseMs?: number
}

export interface GrammarReviewResult {
  correct: boolean
  /** null với thẻ lật. */
  correctOption: 'A' | 'B' | 'C' | 'D' | null
  explanation: string | null
  nextReviewAt: string
  intervalDays: number
}
