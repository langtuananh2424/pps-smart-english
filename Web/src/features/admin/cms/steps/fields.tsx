import { createContext, useContext, useId, useState } from 'react'
import { writeMessage } from '../ui'
import { uploadAudio } from '../questions/upload'
import type { Option } from '../../../lessonSteps/types'
import { newId } from './draft'

export const input = 'min-h-11 w-full min-w-0 rounded-[8px] border border-line bg-surface px-3 py-2 text-sm font-semibold text-ink md:min-h-9'
export const small = 'min-h-11 rounded-[8px] border border-line bg-surface px-3 text-[13px] font-bold text-ink disabled:opacity-50 md:min-h-9'

export function Text({ label, value, onChange, rows, max }: { label: string; value: string | null | undefined; onChange: (v: string) => void; rows?: number; max: number }) {
  const id = useId()
  return (
    <label htmlFor={id} className="flex min-w-0 flex-col gap-1 text-xs font-bold text-ink-secondary">
      {label}
      {rows ? (
        <textarea id={id} rows={rows} maxLength={max} className={input} value={value ?? ''} onChange={(e) => onChange(e.target.value)} />
      ) : (
        <input id={id} maxLength={max} className={input} value={value ?? ''} onChange={(e) => onChange(e.target.value)} />
      )}
    </label>
  )
}

// Mỗi dòng một mục. Giữ chữ đang gõ để dòng trống không bị xóa giữa chừng.
export function ListText({ label, items, onChange, max }: { label: string; items: string[]; onChange: (items: string[]) => void; max: number }) {
  const [raw, setRaw] = useState(() => items.join('\n'))
  return (
    <Text label={label} rows={3} max={max} value={raw} onChange={(v) => {
      setRaw(v)
      onChange(v.split('\n').map((x) => x.trim()).filter(Boolean))
    }} />
  )
}

// Giữ id cũ khi chữ hoặc vị trí không đổi để đáp án đã chọn không mất.
export function toOptions(texts: string[], old: Option[] = []): Option[] {
  const used = new Set<string>()
  return texts.map((text, i) => {
    const hit = old.find((o) => o.text === text && !used.has(o.id)) ?? (old[i] && !used.has(old[i].id) && old.length === texts.length ? old[i] : undefined)
    const id = hit?.id ?? newId()
    used.add(id)
    return { id, text }
  })
}

// Báo màn soạn khóa lại khi đang tải: onChange lúc tải xong giữ nội dung cũ, chữ gõ thêm sẽ mất.
export const UploadingContext = createContext<(busy: boolean) => void>(() => undefined)

export function AudioField({ audioId, url, onChange }: { audioId?: number | null; url?: string; onChange: (id: number | null, url?: string) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const setUploading = useContext(UploadingContext)
  const pick = async (file?: File) => {
    if (!file) return
    setBusy(true)
    setUploading(true)
    setError('')
    try {
      const saved = await uploadAudio(file)
      onChange(saved.id, URL.createObjectURL?.(file))
    } catch (e) {
      setError(writeMessage(e))
    } finally {
      setBusy(false)
      setUploading(false)
    }
  }
  return (
    <div className="flex min-w-0 flex-wrap items-center gap-2 text-xs font-bold text-ink-secondary">
      <label className="flex min-w-0 flex-col gap-1">
        {audioId ? `Âm thanh M${audioId}` : 'Âm thanh (nếu có)'}
        <input type="file" accept="audio/*" disabled={busy} className="max-w-full text-sm" onChange={(e) => {
          const file = e.target.files?.[0]
          e.target.value = ''
          void pick(file)
        }} />
      </label>
      {url && <audio controls preload="none" src={url} className="h-9 max-w-full" />}
      {audioId ? <button type="button" className={small} onClick={() => onChange(null)}>Bỏ âm thanh</button> : null}
      {busy && <span role="status">Đang tải…</span>}
      {error && <span role="alert" className="text-danger-fg">{error}</span>}
    </div>
  )
}
