import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useLocation } from 'react-router'
import type { Bank, ForcedStatus } from '../types'

interface Opts {
  enabled: boolean // bộ Luyện ép
  queryKey: unknown[]
  fetchStatus: () => Promise<ForcedStatus>
  start: (partIds?: number[], queue?: number[]) => Promise<boolean> // mở lượt; queue: hàng đợi để mang sang trang khác; true khi đã mở (kể cả làm tiếp lượt dở)
}

export function selectForcedQueue(status: ForcedStatus | undefined, redo: boolean): number[] {
  if (!status?.byPart) return []
  const parts = status.parts.filter((p) => p.groupId != null)
  const selected = parts.filter((p) => redo ? p.passed === false : p.done === false)
  return (redo && selected.length === 0 ? parts : selected).map((p) => p.groupId as number)
}

// Hàng đợi các phần của Luyện ép (D-224), dùng chung cho tự học, bài giao và khóa IELTS.
// Mỗi lượt chỉ gửi MỘT partId; `queue` gồm cả phần đang mở. Tải lại trang thì dựng lại từ trạng thái máy chủ.
export function useForcedQueue({ enabled, queryKey, fetchStatus, start }: Opts) {
  const q = useQuery({ queryKey: ['forced-parts', ...queryKey], queryFn: fetchStatus, enabled, retry: false, staleTime: 0, gcTime: 0 })
  const [queue, setQueue] = useState<number[]>(useLocation().state?.forcedQueue ?? []) // lượt mở từ trang khác mang theo hàng đợi
  const [error, setError] = useState<string | null>(null)
  const status = q.data

  // ids rỗng hoặc vắng: làm cả bài một lượt như cũ.
  const retry = async (ids?: number[]) => {
    if (!ids || ids.length === 0) {
      setQueue([])
      return start()
    }
    const ok = await start([ids[0]], ids)
    if (ok) {
      setQueue(ids) // giữ cả phần đang mở: máy chủ có thể trả lượt dở của phần khác, phần nào nộp xong mới bỏ phần đó (popup)
      void q.refetch()
    }
    return ok
  }
  // Chưa biết trạng thái các phần (lỗi tải) thì hỏi lại và báo lỗi, không lặng lẽ mở một lượt cả bài.
  const open = async (redo: boolean) => {
    setError(null)
    const s = status ?? (enabled ? (await q.refetch()).data : undefined)
    if (enabled && !s) {
      setError('Không tải được các phần của bài, thử lại sau.')
      return false
    }
    return retry(selectForcedQueue(s, redo))
  }
  // "Bắt đầu": nộp từng phần thì xếp các phần chưa làm, không thì một lượt đầy đủ.
  const begin = () => open(false)
  // "Làm lại" ngoài màn tổng kết: ưu tiên các phần chưa đạt, đạt hết thì mọi phần.
  const redo = () => open(true)
  return { status, loading: enabled && q.isPending, queue, error, retry, begin, redo }
}

// Phần mà lượt đang mở thuộc về (mọi câu của bộ đã lọc cùng một Phần), để ghi "Phần 2/4" đầu bài.
export function currentPart(bank: Bank, status: ForcedStatus | undefined) {
  if (!status?.byPart) return null
  const partOf = (gid?: number | null) => {
    const g = bank.groups?.find((x) => x.id === gid)
    return g ? (g.partId ?? g.id) : null
  }
  const ids = new Set(bank.questions.map((x) => partOf(x.groupId)))
  if (ids.size !== 1) return null
  const i = status.parts.findIndex((p) => p.groupId === [...ids][0])
  return i >= 0 ? { n: i + 1, total: status.parts.length, title: status.parts[i].title ?? `Phần ${i + 1}` } : null
}
