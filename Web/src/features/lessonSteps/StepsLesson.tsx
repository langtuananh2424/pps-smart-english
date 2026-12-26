import type { ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useAuth } from '../../auth/AuthContext'
import { Skeleton } from '../home/BlockState'
import { btnNeutral } from '../lectures/ui'
import { serverGateway, useLessonSteps } from './api'
import { LessonSteps } from './LessonSteps'

// Phần chính của màn bài giảng khi bài học theo bước.
export function StepsLesson({ lessonId, next }: { lessonId: number; next?: ReactNode }) {
  const { user } = useAuth()
  const qc = useQueryClient()
  const q = useLessonSteps(lessonId)
  if (q.isError) {
    return (
      <div role="alert" className="flex flex-wrap items-center gap-3 font-bold text-danger-fg">
        Không tải được bài học.
        <button type="button" className={btnNeutral} onClick={() => void q.refetch()}>Thử lại</button>
      </div>
    )
  }
  if (q.isPending) return <Skeleton className="h-64 w-full" />
  const refresh = () => {
    void qc.invalidateQueries({ queryKey: ['lesson', lessonId, 'progress'] })
    void qc.invalidateQueries({ queryKey: ['me'] })
  }
  return <LessonSteps data={q.data} gateway={serverGateway(lessonId, !!user)} owner={user ? String(user.id) : 'guest'} next={next} onCompleted={refresh} />
}
