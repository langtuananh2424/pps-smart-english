import { useEffect, useRef, useState } from 'react'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { cancelSpeakingRequest, requestSpeaking } from './api'
import { inlineMessage } from './errors'
import { SessionPicker } from './SessionPicker'
import { panelCard } from './Shell'
import { slotDay, slotHour } from './time'
import type { AttemptRef, Live } from './types'
import { isLostError } from './WritingSession'

const INVITED_TITLE = 'Đến lượt bạn thi Nói'

// Chỉ mở link https dù máy chủ đã kiểm: chặn javascript:, http:.
function httpsUrl(url: string | null) {
  try {
    return url && new URL(url).protocol === 'https:' ? url : null
  } catch {
    return null
  }
}

interface Props {
  attempt: AttemptRef
  live: Live // chặng CHOOSE_SESSION, WAITING hoặc SPEAKING
  onChanged: () => Promise<unknown> // đọc lại trạng thái lượt
  onLost: () => void
}

// Thẻ trạng thái Nói và danh sách ca (đặc tả 17.6).
export function SpeakingStatus({ attempt, live, onChanged, onLost }: Props) {
  const { stage, session, speaking } = live
  const choosing = stage === 'CHOOSE_SESSION'
  const booked = stage === 'WAITING' ? session : null
  const invited = stage === 'SPEAKING' && !!speaking?.invited
  const waiting = stage === 'SPEAKING' && !invited && !!speaking?.requested
  const room = invited ? httpsUrl(speaking!.roomUrl) : null
  const [picking, setPicking] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  // Nút vừa bấm có thể đổi hoặc biến mất: đưa focus về tiêu đề thẻ.
  const heading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (!invited) return
    const previous = document.title
    document.title = INVITED_TITLE // để nhận ra khi đang ở tab khác
    return () => { document.title = previous }
  }, [invited])

  const reload = async () => {
    setPicking(false)
    await onChanged()
    heading.current?.focus()
  }
  const send = async (call: typeof requestSpeaking) => {
    setBusy(true)
    setError(null)
    try {
      await call(attempt.attemptId, attempt.guestToken)
    } catch (e) {
      if (isLostError(e)) return onLost()
      setError(inlineMessage(e))
    }
    await reload() // lỗi 409 nghĩa là màn đang cũ
    setBusy(false)
  }
  const status = stage !== 'SPEAKING' ? ''
    : invited ? (room ? `${INVITED_TITLE}.` : `${INVITED_TITLE}. Giáo viên sẽ hướng dẫn vào phòng.`)
    : waiting ? 'Đang chờ giáo viên duyệt' : 'Chờ giáo viên mời thi Nói'

  return (
    <>
      <section className={`${panelCard} w-full`}>
        <h1 ref={heading} tabIndex={-1} className="text-2xl font-black text-ink">{booked ? 'Chờ tới ca thi Nói' : 'Thi Nói'}</h1>
        {booked && (
          <>
            <p className="font-black text-ink first-letter:uppercase">{slotDay(booked.startsAt)}</p>
            <p className="font-semibold text-ink-secondary">{slotHour(booked.startsAt)} · giáo viên sẽ mời bạn vào phòng</p>
          </>
        )}
        <p role="status" className={status ? `font-bold ${invited ? 'text-lg text-brand-strong' : 'text-ink-secondary'}` : 'sr-only'}>{status}</p>
        {room && <a href={room} target="_blank" rel="noopener noreferrer" className={`${pillPrimary} inline-flex items-center justify-center`}>Vào phòng</a>}
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        {(choosing || booked) && <button type="button" disabled={busy} onClick={() => void send(requestSpeaking)} className={pillPrimary}>Xin thi ngay</button>}
        {waiting && <button type="button" disabled={busy} onClick={() => void send(cancelSpeakingRequest)} className={pillNeutral}>Bỏ yêu cầu</button>}
        {(booked || waiting) && (
          <button type="button" aria-expanded={picking} onClick={() => setPicking((v) => !v)} className={pillNeutral}>{booked ? 'Đổi ca' : 'Chọn ca'}</button>
        )}
      </section>
      {(choosing || ((booked || waiting) && picking)) && (
        <SessionPicker attempt={attempt} title={choosing ? 'Hoặc chọn ca' : 'Chọn ca thi Nói'} currentId={choosing ? undefined : session?.id} onChanged={() => void reload()} />
      )}
    </>
  )
}
