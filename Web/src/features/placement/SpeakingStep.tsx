import { useState } from 'react'
import { Modal } from '../practice/Modal'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { deferSpeaking, finishSpeaking } from './api'
import { inlineMessage, isLostError } from './errors'
import { panelCard } from './Shell'
import type { Attempt, AttemptRef } from './types'

// Chỉ mở link https dù máy chủ đã kiểm: chặn javascript:, http:.
function httpsUrl(url: string | null) {
  try {
    return url && new URL(url).protocol === 'https:' ? url : null
  } catch {
    return null
  }
}

export function RoomLink({ url }: { url: string | null }) {
  const room = httpsUrl(url)
  if (!room) return <p className="font-bold text-ink">Giáo viên sẽ hướng dẫn vào phòng.</p>
  return <a href={room} target="_blank" rel="noopener noreferrer" className={`${pillPrimary} inline-flex items-center justify-center`}>Vào phòng</a>
}

interface Props {
  attempt: AttemptRef
  roomUrl: string | null
  canDefer: boolean
  last: boolean // không còn phần nào sau Nói
  onState: (state: Attempt) => void
  onStale: () => void // máy chủ báo sai lúc: đọc lại trạng thái
  onLost: () => void
}

export function SpeakingStep({ attempt, roomUrl, canDefer, last, onState, onStale, onLost }: Props) {
  const [confirm, setConfirm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const doneLabel = last ? 'Đã thi xong' : 'Đã thi xong, làm tiếp'

  const send = async (call: typeof finishSpeaking) => {
    setBusy(true)
    setError(null)
    try {
      onState(await call(attempt.attemptId, attempt.guestToken))
    } catch (e) {
      if (isLostError(e)) return onLost()
      setError(inlineMessage(e))
      onStale()
    } finally {
      setBusy(false)
      setConfirm(false)
    }
  }

  return (
    <section className={`${panelCard} w-full`}>
      <h1 className="text-2xl font-black text-ink">Thi Nói</h1>
      <RoomLink url={roomUrl} />
      {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
      <button type="button" disabled={busy} onClick={() => setConfirm(true)} className={pillNeutral}>{doneLabel}</button>
      {canDefer && <button type="button" disabled={busy} onClick={() => void send(deferSpeaking)} className={pillNeutral}>Làm phần khác trước</button>}
      {confirm && (
        <Modal title="Bạn đã thi Nói xong?" locked={busy} onClose={() => setConfirm(false)}>
          <p className="mt-2 text-sm font-semibold text-ink-secondary">Chỉ xác nhận khi đã thi với giáo viên.</p>
          <div className="mt-5 flex flex-wrap justify-end gap-3">
            <button type="button" disabled={busy} onClick={() => setConfirm(false)} className={`${pillNeutral} !h-11 !text-base`}>Chưa</button>
            <button type="button" disabled={busy} onClick={() => void send(finishSpeaking)} className={`${pillPrimary} !h-11 !text-base`}>{doneLabel}</button>
          </div>
        </Modal>
      )}
    </section>
  )
}
