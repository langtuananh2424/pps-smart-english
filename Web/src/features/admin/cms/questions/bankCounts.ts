import { useQuery } from '@tanstack/react-query'
import { useMemo } from 'react'
import { send } from './api'

// D-213: số bộ theo topic (GET /admin/cms/banks/counts); topic chưa có bộ không có dòng.
export interface TopicCount {
  courseId: number
  topicId: number
  total: number
  draft: number
}

// Key dưới ['admin','cms'] để lệnh ghi CMS làm mới số đếm.
export const useBankCounts = () => useQuery({ queryKey: ['admin', 'cms', 'bank-counts'], queryFn: () => send<TopicCount[]>('GET', '/banks/counts') })

export interface Counts {
  topic: (id: number) => number
  course: (id: number) => number
}

export function useCountLookup(rows: TopicCount[] | undefined): Counts {
  return useMemo(() => {
    const byTopic = new Map<number, number>()
    const byCourse = new Map<number, number>()
    for (const r of rows ?? []) {
      byTopic.set(r.topicId, r.total)
      byCourse.set(r.courseId, (byCourse.get(r.courseId) ?? 0) + r.total)
    }
    return { topic: (id) => byTopic.get(id) ?? 0, course: (id) => byCourse.get(id) ?? 0 }
  }, [rows])
}
