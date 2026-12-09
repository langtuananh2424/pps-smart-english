import { useState } from 'react'
import { Textarea } from '../../../../../components/staff'
import { Labeled, smBtn, smInput } from '../fields'
import { uploadAudio } from '../upload'
import type { EditorProps } from './props'

// D-183: câu của bộ Luyện phản xạ nói: đề ngắn (đọc to bằng giọng máy nếu không có audio), audio mẫu tùy chọn, thời gian trả lời 15–30 giây.
export function SpeakingReflexEditor({ draft, patch }: EditorProps) {
  const p = draft.payload
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (o: Record<string, unknown>) => {
    const next = { ...p, ...o }
    for (const k of ['maxSeconds', 'audioAssetId']) if (next[k] === '' || next[k] == null) delete next[k]
    patch({ payload: next })
  }
  const pick = async (f?: File) => {
    if (!f) return
    setErr('')
    setBusy(true)
    try {
      set({ audioAssetId: (await uploadAudio(f)).id })
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Tải audio thất bại.')
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className="flex flex-col gap-3">
      <Labeled label="Câu hỏi (tối đa 300 ký tự)" htmlFor="sr-prompt">
        <Textarea id="sr-prompt" rows={2} maxLength={300} value={p.prompt ?? ''} onChange={(e) => set({ prompt: e.target.value })} />
      </Labeled>
      <Labeled label="Thời gian trả lời (giây, 15–30)" htmlFor="sr-seconds">
        <input id="sr-seconds" type="number" min={15} max={30} value={p.maxSeconds ?? ''} onChange={(e) => set({ maxSeconds: e.target.value === '' ? '' : Number(e.target.value) })} className={smInput} />
      </Labeled>
      <Labeled label="Audio câu hỏi (tùy chọn)" htmlFor="sr-audio" hint="Không có audio thì trình duyệt đọc câu hỏi bằng giọng máy.">
        <input id="sr-audio" type="file" accept="audio/*" disabled={busy} onChange={(e) => void pick(e.target.files?.[0])} className={smInput} />
      </Labeled>
      {p.audioAssetId != null && (
        <p className="flex items-center gap-3 text-sm font-semibold text-ink-secondary">
          Đã gắn audio #{p.audioAssetId}
          <button type="button" className={smBtn} onClick={() => set({ audioAssetId: null })}>Gỡ audio</button>
        </p>
      )}
      {err && <p role="alert" className="text-sm font-bold text-danger-fg">{err}</p>}
    </div>
  )
}
