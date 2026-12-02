import { useInfiniteQuery, useQueries, useQuery } from '@tanstack/react-query'
import type { PracticeSetDetail, PracticeSetRow } from '../../../exercises/practiceSets/types'
import type { Page } from '../../api'
import { send } from '../questions/api'
import type { CourseTree } from '../questions/types'

const KEY = ['admin', 'cms'] as const

export interface SetFilter { q: string; skill: string; courseId: string; status: string }

export const usePracticeSetList = (f: SetFilter) =>
  useInfiniteQuery({
    queryKey: [...KEY, 'practice-sets', f],
    queryFn: ({ pageParam }) => {
      const p = new URLSearchParams(Object.entries(f).filter(([, v]) => v))
      p.set('limit', '20')
      if (pageParam) p.set('cursor', pageParam)
      return send<Page<PracticeSetRow>>('GET', `/practice-sets?${p}`)
    },
    initialPageParam: '',
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })

export const usePracticeSet = (id: string) =>
  useQuery({ queryKey: [...KEY, 'practice-set', id], queryFn: () => send<PracticeSetDetail>('GET', `/practice-sets/${id}`), enabled: !!id })

export const practiceSetWrites = {
  create: (b: object) => send<PracticeSetDetail>('POST', '/practice-sets', b),
  patch: (id: number, b: object) => send<PracticeSetDetail>('PATCH', `/practice-sets/${id}`, b),
}

// Cây của từng khóa đã chọn (cùng key với useCourseTree của ngân hàng câu hỏi nên dùng chung cache).
export const useCourseTrees = (ids: number[]) =>
  useQueries({ queries: ids.map((id) => ({ queryKey: [...KEY, 'course', String(id)], queryFn: () => send<CourseTree>('GET', `/courses/${id}`) })) })
