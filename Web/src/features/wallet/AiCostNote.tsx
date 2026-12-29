import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../../lib/api'

// GET /api/me/quota/estimate (HV-AI-02): lần chấm này trừ bao nhiêu lượt, còn bao nhiêu (đúng khóa của câu).
export interface AiEstimate {
  task: string
  cost: number
  available: number
  free: boolean // bài giao: không trừ lượt (D-130)
  perSet: boolean // bộ phản xạ: trừ một lần cho cả bộ lúc nộp (D-198)
}

interface Target {
  kind: 'WRITING' | 'SPEAKING'
  questionId: number
  attemptId?: number
  assignmentId?: number
}

export function useAiEstimate({ kind, questionId, attemptId, assignmentId }: Target, enabled = true) {
  const q = new URLSearchParams({ kind, questionId: String(questionId) })
  if (attemptId) q.set('attemptId', String(attemptId))
  if (assignmentId) q.set('assignmentId', String(assignmentId))
  // Nằm dưới ['me', 'quota'] nên mọi chỗ làm mới ví lượt cũng làm mới dòng này.
  return useQuery({
    queryKey: ['me', 'quota', 'estimate', kind, questionId, attemptId ?? null, assignmentId ?? null],
    queryFn: () => api<AiEstimate>(`/me/quota/estimate?${q}`),
    enabled,
    retry: false,
  })
}

export const costText = (e: Pick<AiEstimate, 'cost' | 'available'>) => `Chấm bài trừ ${e.cost} lượt · còn ${e.available} lượt`

// Dòng nhỏ cạnh nút gửi chấm. Lỗi hoặc đang tải thì không hiện gì: nút vẫn dùng được, backend vẫn chặn khi hết lượt.
export function AiCostNote({ target, enabled = true, className = '' }: { target: Target; enabled?: boolean; className?: string }) {
  const est = useAiEstimate(target, enabled).data
  if (!est || est.perSet) return null
  const base = `text-[13px] font-extrabold ${className}`
  if (est.free) return <p className={`${base} text-ink-secondary`}>Bài được giao: không trừ lượt chấm.</p>
  if (est.available < est.cost)
    return (
      <p role="status" className={`${base} text-danger-fg`}>
        Cần {est.cost} lượt chấm, bạn còn {est.available}.{' '}
        <Link to="/vi-luot/mua-them" className="inline-flex min-h-11 items-center text-brand-strong underline">Mua thêm lượt</Link>
      </p>
    )
  return <p className={`${base} text-ink-secondary`}>{costText(est)}</p>
}
