import { CamMascot } from '../../gamification/cam/CamMascot'
import { chip } from '../../lectures/ui'
import { Modal } from '../Modal'
import { pillNeutral, pillPrimary } from '../questions/ui'
import type { ForcedResult } from '../types'
import { HardList } from './HardRow'

interface Props {
  forced: ForcedResult
  attemptId: number
  queue: number[] // gồm cả phần đang mở
  busy: boolean
  error: string | null
  onRetry: (partIds: number[]) => void
  onClose: () => void // đóng hoặc Esc: sang màn tổng kết
}

// D-224: điểm của phần vừa nộp. Không có đáp án hay đúng/sai từng câu (D-142).
export function ForcedPartPopup({ forced: f, attemptId, queue, busy, error, onRetry, onClose }: Props) {
  const idx = f.parts.findIndex((p) => p.inAttempt)
  const cur = f.parts[idx]
  if (!cur || cur.groupId == null) return null
  const doneCount = f.parts.filter((p) => p.done !== false).length
  // Phần kế: hàng đợi đang chạy trước, hết thì phần chưa làm đầu tiên.
  const rest = queue.filter((id) => id !== cur.groupId) // bỏ phần vừa nộp
  const nextId = rest[0] ?? f.parts.find((p) => p.done === false && p.groupId != null)?.groupId ?? null
  const again = () => onRetry([cur.groupId as number, ...rest])
  const next = () => (nextId == null ? onClose() : onRetry([nextId, ...rest.slice(1)]))
  const failed = cur.passed === false // ngưỡng cả bài thì passed null, chỉ hiện số câu
  const btn = (primary: boolean) => `${primary ? pillPrimary : pillNeutral} w-full disabled:opacity-60`
  return (
    <Modal title={cur.title ?? `Phần ${idx + 1}`} locked={busy} onClose={onClose}>
      <div className="mt-3 flex max-h-[70dvh] flex-col items-center gap-3 overflow-y-auto text-center">
        <div className="size-24"><CamMascot mood={failed ? 'oops' : 'happy'} /></div>
        <p className="text-5xl font-black text-brand-strong">{cur.correct}<span className="text-2xl text-ink-muted">/{cur.total}</span></p>
        {cur.passed != null && <span className={`${chip} !self-center ${cur.passed ? 'bg-success-bg text-success-fg' : 'bg-danger-bg text-danger-fg'}`}>{cur.passed ? 'Đạt' : 'Chưa đạt'}</span>}
        <p className="text-sm font-semibold text-ink-secondary">{doneCount}/{f.parts.length} phần</p>
        {f.hardQuestions && f.hardQuestions.length > 0 && <HardList attemptId={attemptId} items={f.hardQuestions} />}
        {error && <p role="alert" className="w-full rounded-md bg-danger-bg px-3 py-2 text-sm font-bold text-danger">{error}</p>}
      </div>
      <div className="mt-4 flex flex-col gap-2">
        {failed ? [
          <button key="a" type="button" disabled={busy} data-autofocus onClick={again} className={btn(true)}>Làm lại phần này</button>,
          <button key="n" type="button" disabled={busy} onClick={next} className={btn(false)}>{nextId == null ? 'Xem tổng kết' : 'Phần tiếp theo'}</button>,
        ] : [
          <button key="n" type="button" disabled={busy} data-autofocus onClick={next} className={btn(true)}>{nextId == null ? 'Xem tổng kết' : 'Phần tiếp theo'}</button>,
          <button key="a" type="button" disabled={busy} onClick={again} className={btn(false)}>Làm lại phần này</button>,
        ]}
      </div>
    </Modal>
  )
}
