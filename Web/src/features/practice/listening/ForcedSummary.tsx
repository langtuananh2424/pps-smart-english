import type { Bank, ForcedResult, ForcedStatus } from '../types'
import { ForcedResultView } from './ForcedResultView'

// Mở lại bộ đã làm một phần: vào thẳng màn tổng kết dựng từ trạng thái các phần, thay cho Intro (D-224).
export const hasProgress = (s: ForcedStatus | undefined): s is ForcedStatus => !!s?.byPart && s.parts.some((p) => p.done)

export function ForcedSummary({ bank, status, onRetry, busy, error, queue }: { bank: Bank; status: ForcedStatus; onRetry: (ids?: number[]) => void; busy: boolean; error: string | null; queue: number[] }) {
  const done = status.parts.filter((p) => p.done)
  const sum = (k: 'correct' | 'total') => done.reduce((n, p) => n + (p[k] ?? 0), 0)
  const correctCount = status.overallCorrect ?? sum('correct')
  const totalCount = status.overallTotal ?? sum('total')
  const forced: ForcedResult = {
    correctCount, totalCount, percent: totalCount > 0 ? (correctCount / totalCount) * 100 : 0, passPct: status.passPct, passed: status.passed ?? null,
    parts: status.parts, attemptNo: Math.max(0, ...done.map((p) => p.attemptNo ?? 0)), hintEveryN: 0,
    byPart: true, allDone: status.allDone ?? false, overallCorrect: status.overallCorrect, overallTotal: status.overallTotal,
  }
  return <ForcedResultView bank={bank} attemptId={0} forced={forced} onRetry={onRetry} busy={busy} error={error} queue={queue} />
}
