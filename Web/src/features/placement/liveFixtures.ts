import { json } from '../../testUtils'
import { saveLive, saveResultRef } from './store'
import type { Live, LiveStep, PlacementResult, Stage } from './types'

// Dữ liệu giả cho test lượt làm bằng link (đặc tả 17.5).
export const PATH = '/kiem-tra-dau-vao'
export const ATT = '/api/placement/attempts/7'
export const step = (skill: string) => `${ATT}/steps/${skill}`
export const err = (status: number, code: string) => json(status, { error: { code, message: `lỗi ${code}` } })
export const guest = () => { saveLive({ attemptId: 7, guestToken: 'tok' }); saveResultRef({ attemptId: 7, guestToken: 'tok' }) } // cùng tab

const LIMIT: Record<string, number | null> = { SPEAKING: null, LISTENING: 1800, READING: 3600, GRAMMAR: 1800, WRITING: 3600 }
export const ORDER = ['SPEAKING', 'LISTENING', 'READING', 'WRITING']

// done: các phần đã xong; current: phần đang tới (vắng khi GRADING, DONE).
export function live(stage: Stage, current: string | null, done: string[] = [], over: Partial<Live> = {}, order = ORDER): Live {
  const steps: LiveStep[] = order.map((skill) => ({ skill, timeLimitSec: LIMIT[skill], status: done.includes(skill) ? 'DONE' : skill === current ? 'CURRENT' : 'TODO' }))
  return { stage, code: 'ABCD2345', steps, remainingSec: null, canDefer: false, speaking: null, serverNow: '2026-12-26T00:00:00Z', refreshSec: 10, ...over }
}

export const result = (over: Partial<PlacementResult> = {}): PlacementResult => ({
  attemptId: 7, testId: 1, testTitle: 'IELTS đủ kỹ năng', kind: 'IELTS', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: null,
  skills: { LISTENING: { correct: 6, total: 8, percent: 75, band: 6, level: null } }, pendingSkills: ['WRITING', 'SPEAKING'], manualSkills: {}, ...over,
})

export const attempt = (l: Live, r: PlacementResult | null = null) => ({ status: l.stage === 'DONE' || l.stage === 'GRADING' ? 'SUBMITTED' : 'IN_PROGRESS', remainingSec: 0, result: r ?? undefined, live: l })

const choice = (id: number, skill: string) => ({ id, skill, type: 'CHOICE_ONE', prompt: `Câu hỏi ${skill}`, payload: null, choices: [{ id: id * 10, label: 'A', content: 'Alpha' }, { id: id * 10 + 1, label: 'B', content: 'Beta' }] })
export const writingQuestion = { id: 21, skill: 'WRITING', type: 'WRITING', instruction: 'Write at least 150 words.', prompt: 'Describe the chart', payload: { task: 'Viết báo cáo', requiredWords: 150, ieltsTask: 'TASK1' } }
export const paper = (skill: string, over: Record<string, unknown> = {}) => () => json(200, {
  skill, deadlineAt: 'x', remainingSec: 1800, timeLimitSec: LIMIT[skill], groups: [], draft: [],
  questions: [skill === 'WRITING' ? writingQuestion : choice({ LISTENING: 11, READING: 12, GRAMMAR: 13 }[skill]!, skill)], ...over,
})

export const speakingSet = () => json(200, {
  groups: [],
  questions: [
    { id: 32, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Part 2', payload: { part: 2, prompt: 'Describe a trip', cueCard: ['where you went', 'who with'] } },
    { id: 31, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Do you work or study?', payload: { part: 1, prompt: 'Do you work or study?' } },
  ],
})
