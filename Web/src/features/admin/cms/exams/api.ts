import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../../lib/api'
import type { PlacementKind } from '../questions/types'
import type { Level } from '../../../placement/types'

export interface Bank {
  id: number
  topicId: number | null
  lessonId: number | null
  title: string
  status: 'DRAFT' | 'PUBLISHED'
  questionCount: number
  timeLimitSec: number | null
  writingTimeLimitSec?: number | null // D-262: trống = mặc định 60 phút
  skillTimeLimits?: Partial<Record<string, number>> | null // D-263: giây theo phần tự chấm, cho ca thi
  mode: string
  purpose: string
  placementKind: PlacementKind | null
}
export interface BankQuestion {
  id: number
  type: string
  prompt: string
  skill: string
  sortOrder: number
}
export interface BankDetail {
  bank: Bank
  questions: BankQuestion[]
}
export interface Course {
  id: number
  title: string
  status: 'DRAFT' | 'PUBLISHED'
  examBankId: number | null
  examUnlockPercent: number
  examRetakes: number
  bandFrom?: number | null
  bandTo?: number | null
  skills?: string[] // D-247: rỗng = khóa toàn diện
}
export interface Topic {
  id: number
  title: string
  chapterTestBankId: number | null
  chapterTestRetakes: number
}
export interface CourseTree {
  course: Course
  levels: { topics: { topic: Topic }[] }[]
}
export interface BandRule {
  skill: string
  minPercent: number
  band: number
}
export interface LevelRule {
  skill: string
  minPercent: number
  level: Level
}
export interface LevelCourse {
  level: Level
  courseId: number | null
  courseTitle: string | null
}

export const SKILLS = ['LISTENING', 'READING', 'GRAMMAR'] as const
// Bảng band đề thi khóa (D-167) thêm Viết, Nói; bảng đề đầu vào chỉ ba kỹ năng đầu.
export const BANK_SKILLS = ['LISTENING', 'READING', 'GRAMMAR', 'WRITING', 'SPEAKING'] as const
export const SKILL_LABEL: Record<string, string> = { LISTENING: 'Nghe', READING: 'Đọc', GRAMMAR: 'Ngữ pháp', WRITING: 'Viết', SPEAKING: 'Nói' }
export const isPlacement = (b: Bank) => b.purpose === 'PLACEMENT'

const BASE = '/admin/cms'
const KEY = 'cms-exams'
const call = <T>(method: string, path: string, body?: unknown) =>
  api<T>(BASE + path, { method, body: body === undefined ? undefined : JSON.stringify(body) })

export const usePlacementBanks = () => useQuery({ queryKey: [KEY, 'placement'], queryFn: () => call<Bank[]>('GET', '/placement/banks') })
export const useBankDetail = (id: string) => useQuery({ queryKey: [KEY, 'bank', id], queryFn: () => call<BankDetail>('GET', `/banks/${id}`), enabled: !!id })
export const usePlacementConfig = () =>
  useQuery({ queryKey: [KEY, 'config'], queryFn: () => call<{ maxRetakes: number | null }>('GET', '/placement/config') })
export const useBandRules = (enabled = true) => useQuery({ queryKey: [KEY, 'rules'], queryFn: () => call<BandRule[]>('GET', '/placement/band-rules'), enabled })
export const useBankBandRules = (id: number, enabled = true) =>
  useQuery({ queryKey: [KEY, 'bank-rules', id], queryFn: () => call<BandRule[]>('GET', `/banks/${id}/band-rules`), enabled })
// D-267: bảng riêng của đề đầu vào IELTS.
export const usePlacementBankRules = (id: number, enabled = true) =>
  useQuery({ queryKey: [KEY, 'placement-bank-rules', id], queryFn: () => call<BandRule[]>('GET', `/placement/banks/${id}/band-rules`), enabled })
export const useLevelRules = (id: number, enabled = true) =>
  useQuery({ queryKey: [KEY, 'level-rules', id], queryFn: () => call<LevelRule[]>('GET', `/placement/banks/${id}/level-rules`), enabled })
// D-268: bảng CEFR chung, kỹ năng đề không đặt bảng riêng thì dùng bảng này.
export const useCefrRules = (enabled = true) =>
  useQuery({ queryKey: [KEY, 'cefr-rules'], queryFn: () => call<LevelRule[]>('GET', '/placement/level-rules'), enabled })
export const useLevelCourses = () =>
  useQuery({ queryKey: [KEY, 'level-courses'], queryFn: () => call<LevelCourse[]>('GET', '/placement/level-courses') })
// Một trang tối đa 100 khóa; shortcut: chưa phân trang tiếp, khi vượt 100 khóa thì thêm tìm kiếm.
export const useCourses = () =>
  useQuery({ queryKey: [KEY, 'courses'], queryFn: () => call<{ data: Course[] }>('GET', '/courses?limit=100'), select: (d) => d.data })
export const useCourseTree = (id: string) =>
  useQuery({ queryKey: [KEY, 'tree', id], queryFn: () => call<CourseTree>('GET', `/courses/${id}`), enabled: !!id })

// Đề thi khóa = bộ mode EXAM của từng topic (BE không có API liệt kê theo khóa).
export function useTopicBanks(topicIds: number[]) {
  const results = useQueries({
    queries: topicIds.map((id) => ({ queryKey: [KEY, 'topic-banks', id], queryFn: () => call<Bank[]>('GET', `/topics/${id}/banks`) })),
  })
  return {
    pending: results.some((r) => r.isPending),
    error: results.find((r) => r.isError)?.error,
    banks: results.flatMap((r) => r.data ?? []).filter((b) => b.mode === 'EXAM'),
  }
}

export type BankPatch = { title?: string; timeLimitSec?: number; writingTimeLimitSec?: number; skillTimeLimits?: Record<string, number> }

export const examApi = {
  createPlacement: (b: { title: string; timeLimitSec: number; kind: PlacementKind }) => call<Bank>('POST', '/placement/banks', b),
  patchBank: (id: number, b: BankPatch) => call<Bank>('PATCH', `/banks/${id}`, b),
  setPublished: (bank: Bank, published: boolean) =>
    call<Bank>('POST', `${isPlacement(bank) ? '/placement' : ''}/banks/${bank.id}/${published ? 'publish' : 'unpublish'}`),
  patchCourse: (id: number, b: Record<string, unknown>) => call<Course>('PATCH', `/courses/${id}`, b),
  patchTopic: (id: number, b: Record<string, unknown>) => call<Topic>('PATCH', `/topics/${id}`, b),
  putConfig: (maxRetakes: number | null) => call<{ maxRetakes: number | null }>('PUT', '/placement/config', { maxRetakes }),
  putBankRules: (id: number, rules: BandRule[]) => call<BandRule[]>('PUT', `/banks/${id}/band-rules`, { rules }),
  putPlacementBankRules: (id: number, rules: BandRule[]) => call<BandRule[]>('PUT', `/placement/banks/${id}/band-rules`, { rules }),
  putRules: (rules: BandRule[]) => call<BandRule[]>('PUT', '/placement/band-rules', { rules }),
  putLevelRules: (id: number, rules: LevelRule[]) => call<LevelRule[]>('PUT', `/placement/banks/${id}/level-rules`, { rules }),
  putCefrRules: (rules: LevelRule[]) => call<LevelRule[]>('PUT', '/placement/level-rules', { rules }),
  putLevelCourses: (courses: Pick<LevelCourse, 'level' | 'courseId'>[]) => call<LevelCourse[]>('PUT', '/placement/level-courses', { courses }),
}

// Mọi lệnh ghi xong thì làm mới dữ liệu của màn đề thi.
export function useExamWrite<V, T>(fn: (v: V) => Promise<T>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries({ queryKey: [KEY] }) })
}
