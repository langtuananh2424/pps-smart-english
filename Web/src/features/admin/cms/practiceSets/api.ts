import { useQueries, useQuery } from '@tanstack/react-query'
import type { PracticeSetDetail, PracticeSetRow } from '../../../exercises/practiceSets/types'
import { usePagedList } from '../../api'
import { send } from '../questions/api'
import type { CourseTree } from '../questions/types'

const KEY = ['admin', 'cms'] as const

export type SetFilter = { q: string; skill: string; courseId: string; status: string }

export const usePracticeSetList = (f: SetFilter, page: number) =>
  usePagedList<PracticeSetRow>(['cms', 'practice-sets'], '/admin/cms/practice-sets', f, page)

export const usePracticeSet = (id: string) =>
  useQuery({ queryKey: [...KEY, 'practice-set', id], queryFn: () => send<PracticeSetDetail>('GET', `/practice-sets/${id}`), enabled: !!id })

export const practiceSetWrites = {
  create: (b: object) => send<PracticeSetDetail>('POST', '/practice-sets', b),
  patch: (id: number, b: object) => send<PracticeSetDetail>('PATCH', `/practice-sets/${id}`, b),
}

// Cây của từng khóa đã chọn (cùng key với useCourseTree của ngân hàng câu hỏi nên dùng chung cache).
export const useCourseTrees = (ids: number[]) =>
  useQueries({ queries: ids.map((id) => ({ queryKey: [...KEY, 'course', String(id)], queryFn: () => send<CourseTree>('GET', `/courses/${id}`) })) })
