import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import { GOALS, HOURS, SELF_LEVELS, SKILLS, STEP_META } from './content'
import type { Goal, QaAnswers } from './schema'

// #130: chữ của Q&A do Phòng Đào tạo sửa trong CMS (GET /api/qa/content). Mã câu trả lời cố định;
// icon và màu thẻ mục tiêu vẫn lấy theo mã ở content.ts. Không tải được thì dùng bản trong content.ts.
export interface StepText { topic: string; title: string; description: string | null }
export interface OptionText { code: string; label: string; description: string | null; enabled: boolean }
export interface QaContentDto { steps: StepText[]; selfLevels: OptionText[]; goals: OptionText[]; weeklyHours: OptionText[]; skills: OptionText[] }

export type Option<T extends string> = { value: T; label: string; desc: string; enabled: boolean; icon?: string; tile?: string }
export interface QaContent {
  steps: { topic: string; title: string; desc: string }[]
  selfLevels: Option<QaAnswers['selfLevel']>[]
  goals: Option<Goal>[]
  weeklyHours: Option<QaAnswers['weeklyHours']>[]
  skills: Option<QaAnswers['skills'][number]>[]
}

type Base<T extends string> = { value: T; label: string; desc: string; icon?: string; tile?: string }
const local = <T extends string>(list: Base<T>[]): Option<T>[] => list.map((o) => ({ ...o, enabled: true }))

export const DEFAULT_CONTENT: QaContent = {
  steps: STEP_META.map((s) => ({ ...s })),
  selfLevels: local(SELF_LEVELS),
  goals: local(GOALS),
  weeklyHours: local(HOURS),
  skills: local(SKILLS),
}

// Theo thứ tự của máy chủ, bỏ mã lạ; mã thiếu (máy chủ cũ hơn web) nối vào cuối theo bản mặc định.
function merge<T extends string>(server: OptionText[] | undefined, fallback: Option<T>[]): Option<T>[] {
  if (!server?.length) return fallback
  const byCode = new Map(fallback.map((o) => [o.value as string, o]))
  const out = server.flatMap((s) => {
    const f = byCode.get(s.code)
    return f ? [{ ...f, label: s.label, desc: s.description ?? '', enabled: s.enabled }] : []
  })
  const seen = new Set(out.map((o) => o.value))
  return [...out, ...fallback.filter((o) => !seen.has(o.value))]
}

export function toContent(d: QaContentDto | undefined): QaContent {
  if (!d) return DEFAULT_CONTENT
  return {
    steps: d.steps?.length === 4 ? d.steps.map((s) => ({ topic: s.topic, title: s.title, desc: s.description ?? '' })) : DEFAULT_CONTENT.steps,
    selfLevels: merge(d.selfLevels, DEFAULT_CONTENT.selfLevels),
    goals: merge(d.goals, DEFAULT_CONTENT.goals),
    weeklyHours: merge(d.weeklyHours, DEFAULT_CONTENT.weeklyHours),
    skills: merge(d.skills, DEFAULT_CONTENT.skills),
  }
}

/** Lựa chọn hiện cho người làm: bỏ lựa chọn đã ẩn, trừ khi câu trả lời cũ đang chọn nó (để còn bỏ chọn được). */
export const visible = <T extends string>(list: Option<T>[], selected: readonly (T | undefined)[]) =>
  list.filter((o) => o.enabled || selected.includes(o.value))

export const useQaContent = () =>
  useQuery({
    queryKey: ['qa', 'content'],
    queryFn: () => api<QaContentDto>('/qa/content'),
    select: toContent,
    staleTime: 10 * 60_000,
    retry: false,
  })
