import { useQuery } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'
import type { LessonStepsData, QuestionState, StepsGateway } from './types'

export const stepsKey = (lessonId: number) => ['lesson', lessonId, 'steps']

// Không tự refetch giữa chừng: trạng thái đang làm nằm ở màn học.
export const useLessonSteps = (lessonId: number) =>
  useQuery({
    queryKey: stepsKey(lessonId),
    queryFn: () => api<LessonStepsData>(`/lessons/${lessonId}/steps`),
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
  })

// Khách học thử: chỉ chấm, không lưu trên máy chủ.
export function serverGateway(lessonId: number, signedIn: boolean): StepsGateway {
  const base = `/lessons/${lessonId}/steps`
  return {
    check: (stepId, questionId, answer, tries) => postJson<QuestionState>(`${base}/${stepId}/check`, { questionId, answer, attempt: tries }),
    pass: async (stepId) => {
      if (signedIn) await postJson(`${base}/${stepId}/pass`, {})
    },
    complete: async () => {
      if (signedIn) await postJson(`${base}/complete`, {})
    },
  }
}
