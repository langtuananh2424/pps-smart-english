import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../lib/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { chooseSlot, fetchSlots } from './api'
import { inlineMessage } from './errors'
import { slotDay, slotHour } from './time'
import type { AttemptRef } from './types'

const ERRORS: Record<string, string> = {
  placement_session_full: 'Ca đã đủ người, hãy chọn ca khác.',
  placement_session_unavailable: 'Ca này không còn nhận đăng ký, hãy chọn ca khác.',
  placement_session_locked: 'Bạn không còn đổi được ca.',
}

interface Props {
  attempt: AttemptRef
  currentId?: number
  skills: string // phần thi của ca: "Viết", "Nói" hoặc "Viết, Nói"
  onChanged: () => void // đọc lại trạng thái lượt
}

export function SessionPicker({ attempt, currentId, skills, onChanged }: Props) {
  const slots = useQuery({
    queryKey: ['placement', 'slots', attempt.attemptId],
    queryFn: () => fetchSlots(attempt.attemptId, attempt.guestToken),
    gcTime: 0,
    retry: false,
  })
  const [busy, setBusy] = useState(false)
  const Heading = currentId == null ? 'h1' : 'h2' // đổi ca nằm dưới tiêu đề của màn chờ
  const [error, setError] = useState<string | null>(null)

  const choose = async (id: number) => {
    setBusy(true)
    setError(null)
    try {
      await chooseSlot(attempt.attemptId, id, attempt.guestToken)
      onChanged()
    } catch (e) {
      const code = e instanceof ApiError ? e.code : ''
      setError(ERRORS[code] ?? inlineMessage(e))
      if (code === 'placement_session_locked') onChanged()
      else void slots.refetch()
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Chọn ca thi" className="mx-auto flex w-full max-w-2xl flex-col gap-3">
      <Heading className="text-center text-xl font-black text-ink">Chọn ca thi {skills}</Heading>
      {error && <p role="alert" className="rounded-md bg-danger-bg px-4 py-3 text-sm font-bold text-danger">{error}</p>}
      {slots.isPending && <p role="status" className="text-center font-bold text-ink-secondary">Đang tải ca thi…</p>}
      {slots.isError && (
        <div role="alert" className="flex flex-col items-center gap-2">
          <p className="font-semibold text-ink-secondary">{inlineMessage(slots.error)}</p>
          <button type="button" onClick={() => void slots.refetch()} className={pillNeutral}>Thử lại</button>
        </div>
      )}
      {slots.data?.length === 0 && (
        <div className="flex flex-col items-center gap-2">
          <p className="font-semibold text-ink-secondary">Chưa có ca thi. Hãy quay lại sau, mã dự thi vẫn dùng được.</p>
          <button type="button" onClick={() => void slots.refetch()} disabled={slots.isFetching} className={pillNeutral}>Làm mới</button>
        </div>
      )}
      <ul className="flex flex-col gap-3">
        {slots.data?.map((s) => (
          <li key={s.id} className="flex items-center justify-between gap-3 rounded-lg border border-line bg-surface p-4">
            <div>
              <p className="font-black text-ink first-letter:uppercase">{slotDay(s.startsAt)}</p>
              <p className="text-sm font-semibold text-ink-secondary">
                {slotHour(s.startsAt)}, vào thi đến {slotHour(s.entryUntil)} · {s.seatsLeft > 0 ? `còn ${s.seatsLeft} chỗ` : 'đã đủ người'}
              </p>
            </div>
            <button
              type="button"
              disabled={busy || s.id === currentId || s.seatsLeft <= 0}
              aria-label={`${s.id === currentId ? 'Đã chọn' : 'Chọn'} ca ${slotHour(s.startsAt)} ${slotDay(s.startsAt)}`}
              onClick={() => void choose(s.id)}
              className={`${pillPrimary} shrink-0`}
            >
              {s.id === currentId ? 'Đã chọn' : 'Chọn'}
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
