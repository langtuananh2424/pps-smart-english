import { DropdownSelect } from '../../../components/DropdownSelect'
import type { PracticeSetCard } from './types'

export const topicsOf = (sets: PracticeSetCard[]) => [...new Map(sets.flatMap((s) => s.topics).map((t) => [t.id, t])).values()]

// Đề không gắn chủ đề nào là đề dùng chung nên luôn hiện (khớp topicId của backend).
export const matchTopic = (s: PracticeSetCard, topic: string) => !topic || !s.topics.length || s.topics.some((t) => String(t.id) === topic)

export function TopicSelect({ topics, value, onChange }: { topics: { id: number; title: string }[]; value: string; onChange: (v: string) => void }) {
  if (!topics.length) return null
  return (
    <label className="flex items-center gap-2 text-sm font-extrabold text-ink">
      Chủ đề
      <DropdownSelect value={value} onChange={(e) => onChange(e.target.value)} className="min-h-12 min-w-0 rounded-sm border border-line-input bg-input px-3 text-base font-semibold md:min-h-11 md:text-sm">
        <option value="">Tất cả</option>
        {topics.map((t) => (
          <option key={t.id} value={t.id}>
            {t.title}
          </option>
        ))}
      </DropdownSelect>
    </label>
  )
}
