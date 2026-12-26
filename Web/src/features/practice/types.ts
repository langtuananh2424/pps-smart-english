export type Id = number | string

export interface Choice { id: number; label: string; content: string; contentHtml?: string | null }
// D-134: ảnh gắn câu; url đã ký sẵn, displaySize là cỡ theo khung.
export interface QuestionMedia { assetId: number; url: string; width: number; height: number; role: 'INLINE' | 'DIAGRAM'; displaySize: 'SM' | 'MD' | 'LG' | 'FULL'; altText: string }
// FR-EX-03: giải thích riêng của một phương án (chỉ có ở kết quả đã nộp và câu khóa sai).
export interface ChoiceNote { label: string; correct: boolean; explanation: string }
export interface Hint { id: number; content: string; detail?: string | null }
export interface Question {
  id: number
  type: string
  variant?: string | null
  instruction?: string
  prompt: string
  // eslint-disable-next-line @typescript-eslint/no-explicit-any -- payload khác nhau theo dạng, mỗi renderer tự đọc
  payload: any
  choices?: Choice[]
  hints?: Hint[]
  groupId?: number | null
  promptHtml?: string | null
  media?: QuestionMedia[]
}
// D-133: bài đọc/audio dùng chung; passageHtml đã được máy chủ làm sạch.
// D-154: bố cục dùng chung của nhóm; html đã được máy chủ làm sạch, {slot} là chỗ trống của câu có payload.slot trùng.
export interface LayoutImage { url: string; width: number; height: number }
export type CardStyle = 'AD' | 'MESSAGE' | 'SIGN' | 'PLAIN'
export type GroupLayout =
  | { kind: 'OPTIONS'; title?: string; options: { id: string; text: string }[]; reuse?: boolean; display?: 'LIST' | 'GRID' }
  | { kind: 'TEXT'; html: string; bank?: { words: { id: string; text: string }[]; reuse?: boolean } }
  | { kind: 'NOTE'; title?: string; lines: { html: string }[] }
  | { kind: 'TABLE'; title?: string; header: string[]; rows: string[][] }
  | { kind: 'FLOW'; title?: string; steps: string[] }
  | { kind: 'FORM'; title?: string; rows: { label: string; slot?: string; value?: string }[] }
  | { kind: 'CARD'; title?: string; style: CardStyle; html: string } // D-261: đoạn ngắn (quảng cáo, tin nhắn, biển báo), không có chỗ trống
  | { kind: 'DIAGRAM'; title?: string; image?: LayoutImage; points: { slot: string; x: number; y: number }[] }
  | { kind: 'MAP'; title?: string; image?: LayoutImage; points: { id: string; x?: number; y?: number }[] }
export interface BankGroup { id: number; title: string | null; instruction: string | null; passageHtml: string | null; sortOrder: number; hasAudio: boolean; audioDurationMs: number | null; hasVideo?: boolean; videoUrl?: string | null; videoYoutubeId?: string | null; layout?: GroupLayout | null; partId?: number | null; playLimit?: number | null }
// D-135: FREE tự do · EXAM tự phát, ít lượt · LOCKED (Luyện ép) không tua, nghe lại khi audio đã hết.
export type PlaybackMode = 'FREE' | 'EXAM' | 'LOCKED'
export interface Bank {
  id: number
  title: string
  lessonId: number | null
  isTrial: boolean
  mode: 'PRACTICE' | 'EXAM'
  timeLimitSec: number | null
  questions: Question[]
  groups?: BankGroup[]
  playbackMode?: PlaybackMode
  playLimit?: number | null // mặc định của bộ, KHÔNG phải số lượt còn lại
  ielts?: boolean // D-161: bộ thuộc khóa có cờ "Khóa IELTS" mở khung thi IELTS
  skill?: 'LISTENING' | 'READING' | 'WRITING' | 'SPEAKING' | 'GRAMMAR_VOCAB' // D-58: kỹ năng của topic chứa bộ
}

// Đáp án một câu theo từng dạng (D-66); WRITING/SPEAKING không có.
export type Answer = Record<string, unknown>
export type Answers = Record<number, Answer | undefined>
export interface AnswerItem { questionId: number; answer: Answer }

// D-145: phiên Viết/Nói mới nhất của một câu trong lượt; id là sessionId (Viết) hoặc submissionId (Nói). Không có điểm.
export interface AiSession { questionId: number; kind: 'WRITING' | 'SPEAKING'; id: number; status: 'NOT_SUBMITTED' | 'GRADING' | 'GRADED' | 'FAILED'; reason?: 'UNCLEAR' | null }
// D-158: khớp ReflexProgress.View của backend. Không có điểm hay bản sửa (D-147), chỉ cờ đạt và số lần.
export interface ReflexProgress {
  writingFirst: boolean
  writeUsed: number
  writeMax: number
  writePassed: boolean
  writePending: boolean
  speakOpen: boolean
  recordUsed: number
  recordMax: number
  maxSeconds: number
}
export interface AttemptSummary { id: number; bankId: number; startedAt: string; submittedAt: string | null; score: number | null; maxScore: number | null }
export interface Started { id: number; bankId: number; startedAt: string; timeLimitSec: number | null; mode?: 'PRACTICE' | 'EXAM' | null }
// D-150: kiểm tra từng câu. checksLeft = số lần kiểm tra còn lại; câu khóa khi đúng hoặc checksLeft = 0. Không có đáp án.
// D-163: correctAnswer và explanation chỉ có khi câu hết lượt thử mà vẫn sai.
export interface CheckState { questionId: number; correct: boolean; checksLeft: number; wrongCount: number; correctAnswer?: Answer | null; explanation?: string | null; choiceNotes?: ChoiceNote[] | null }
// mode: D-151, chế độ của lượt
export interface Progress { attemptId: number; timeLimitSec?: number; remainingSec?: number; paused: boolean; answers?: AnswerItem[]; mode?: 'PRACTICE' | 'EXAM'; retry?: { maxRetries: number; hintAfterWrong: number; checks: CheckState[] } }

export interface QuestionResult {
  questionId: number
  isCorrect: boolean | null
  correctAnswer?: Answer | null
  explanation?: string | null
  choiceNotes?: ChoiceNote[] | null
  feedback?: string | null
  aiRefunded?: boolean // có aiFailure: lượt AI của câu đã được hoàn (bài giao không trừ lượt)
  aiFailure?: string | null // D-147: lý do câu Viết/Nói không chấm được (đã hoàn lượt AI, tính 0 điểm)
}
export interface Metric { key: string; label: string; answered: number; correct: number; credit: number; accuracy: number | null; ungraded: number; aiGraded: number; aiAverageScore: number | null }
export interface Breakdown { correct: number; wrong: number; ungraded: number; bySkill: Metric[]; byType: Metric[]; byGrammar: Metric[]; wrongQuestions: { questionId: number; wrongCount: number }[] }
// D-142: kết quả Luyện ép chỉ có số câu đúng và đạt/chưa đạt. hardQuestions chỉ có ở lượt chia hết cho hintEveryN.
export interface ForcedResult {
  correctCount: number; totalCount: number; percent: number; passPct?: number | null; passed: boolean | null
  // inAttempt false: part không có trong lượt này, số liệu của lượt trước (D-210). groupId null: câu không thuộc nhóm.
  // D-224: phần chưa làm có correct null, done false. byPart: nộp từng phần; overall* chỉ có khi allDone.
  parts: { groupId: number | null; title: string | null; correct: number | null; total: number; passPct?: number | null; passed?: boolean | null; inAttempt?: boolean; done?: boolean; attemptNo?: number }[]
  attemptNo: number; hintEveryN: number; partRetry?: boolean
  byPart?: boolean; allDone?: boolean; overallCorrect?: number | null; overallTotal?: number | null
  hardQuestions?: { questionId: number; prompt: string; wrongCount: number; hasScript?: boolean }[] // hasScript vắng coi như có
}
// GET .../forced-parts: trạng thái các phần trước khi bắt đầu lượt (D-224).
export interface ForcedStatus {
  byPart: boolean
  allDone?: boolean
  passed?: boolean | null
  overallCorrect?: number | null
  overallTotal?: number | null
  passPct?: number | null
  parts: ForcedResult['parts']
}
export interface PlayGrant { playbackMode: PlaybackMode; playNo?: number; playLimit?: number; remaining?: number; url: string; expiresAt: string }
export interface PlayState { playNo: number; completed: boolean; playLimit?: number | null; remaining?: number | null }
export interface ScriptView { questionId: number; text?: string | null; html?: string | null }

export interface AttemptBands {
  skills: Record<string, { correct: number; total: number; percent: number; band: number | null }>
  overall: number | null
  gradingPending: boolean
}

export interface AttemptResult {
  id: number
  bankId: number
  submittedAt?: string
  score?: number
  maxScore?: number
  bands?: AttemptBands | null
  results?: QuestionResult[]
  pendingJobs?: number[]
  aiQuotaRequired?: boolean
  products?: { id: number; name: string }[]
  assignment?: { classId: number; id: number } // chỉ ở GET lượt của bài giao
  passPct?: number // D-145: ngưỡng đạt của bộ (%), mặc định 70
  passed?: boolean // vắng khi còn câu AI chấm dở, bài kiểm tra đầu vào hoặc Luyện ép
  // D-147: còn câu AI chưa chốt thì máy chủ không trả score, results, breakdown, passed (chỉ maxScore, pendingJobs)
  breakdown?: Breakdown // chỉ có ở GET lượt đã nộp, không phải Luyện ép
  forced?: ForcedResult // có thì là lượt Luyện ép: không có score/results/breakdown
}

export interface QuestionProps {
  question: Question
  value: Answer | undefined
  onChange: (v: Answer | undefined) => void
  disabled?: boolean
  checkState?: CheckState
  layout?: GroupLayout | null // bố cục của nhóm chứa câu (danh sách lựa chọn, hộp từ)
  inlinePrompt?: boolean // Player: câu tự vẽ đề (ô trống nằm trong câu) thì Player không in đề riêng
}
