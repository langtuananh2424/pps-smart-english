import { useQuery } from '@tanstack/react-query'
import { api, postJson } from '../../../lib/api'
import type { Started } from '../../practice/types'
import type { PracticeSetCard } from './types'

// Lọc kỹ năng/chủ đề làm phía client trên một lần tải để tab chỉ hiện kỹ năng có đề.
export const usePracticeSets = (courseId: number) =>
  useQuery({ queryKey: ['me', 'practice-sets', courseId], queryFn: () => api<PracticeSetCard[]>(`/me/courses/${courseId}/practice-sets`) })

// courseId bắt buộc với đề luyện tập để backend kiểm quyền theo khóa.
export const startPracticeSet = (bankId: number, courseId: number, partIds?: number[]) =>
  postJson<Started>(`/banks/${bankId}/attempts`, partIds ? { courseId, partIds } : { courseId })
