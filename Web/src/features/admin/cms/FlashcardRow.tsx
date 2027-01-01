import { useState } from 'react'
import { Button, IconButton, staffIcon } from '../../../components/staff'
import { writeMessage } from './ui'
import { uploadAudio, uploadImage } from './questions/upload'
import type { Flashcard } from '../../flashcards/api'
import type { CardBody } from './flashcardApi'
import { DeleteButton } from './DeleteButton'

const TEXT = [
  ['word', 'Từ', 300],
  ['partOfSpeech', 'Từ loại', 100],
  ['pronunciation', 'Phiên âm', 600],
  ['meaning', 'Nghĩa', 4000],
  ['example', 'Ví dụ', 4000],
] as const
const MEDIA = [
  ['audioAssetId', 'Audio', 'audio/mpeg,audio/mp4,audio/wav,audio/ogg', (f: File) => uploadAudio(f)],
  ['imageAssetId', 'Ảnh', 'image/png,image/jpeg,image/gif,image/webp', (f: File) => uploadImage(f)],
] as const

type Draft = Record<(typeof TEXT)[number][0] | (typeof MEDIA)[number][0], string>

const toDraft = (c?: Flashcard): Draft => ({
  word: c?.word ?? '',
  partOfSpeech: c?.partOfSpeech ?? '',
  pronunciation: c?.pronunciation ?? '',
  meaning: c?.meaning ?? '',
  example: c?.example ?? '',
  audioAssetId: c?.audioAssetId ? `M${c.audioAssetId}` : '',
  imageAssetId: c?.imageAssetId ? `M${c.imageAssetId}` : '',
})

// Mã thư viện media: "M12" hoặc "12"; rỗng = không có; chữ khác thành 0 để máy chủ báo lỗi.
const assetId = (v: string) => (v.trim() ? Number(v.trim().replace(/^m/i, '')) || 0 : null)
export const toBody = (d: Draft): CardBody => ({
  word: d.word,
  partOfSpeech: d.partOfSpeech,
  pronunciation: d.pronunciation,
  meaning: d.meaning,
  example: d.example,
  audioAssetId: assetId(d.audioAssetId),
  imageAssetId: assetId(d.imageAssetId),
})

type Props = {
  card?: Flashcard // không có = dòng thêm mới
  label: string
  note?: string
  onSave: (b: CardBody) => Promise<unknown>
  onDelete?: () => void
  onMove?: (dir: -1 | 1) => void
  first?: boolean
  last?: boolean
}

export function FlashcardRow({ card, label, note, onSave, onDelete, onMove, first, last }: Props) {
  const [draft, setDraft] = useState(() => toDraft(card))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const dirty = JSON.stringify(draft) !== JSON.stringify(toDraft(card))

  const run = async (task: () => Promise<unknown>) => {
    setBusy(true)
    setError('')
    try {
      await task()
    } catch (e) {
      setError(writeMessage(e))
    } finally {
      setBusy(false)
    }
  }
  // Enter lưu dòng; dòng thêm mới xóa trắng để nhập tiếp.
  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    if (busy || !draft.word.trim()) return
    void run(async () => {
      await onSave(toBody(draft))
      if (!card) setDraft(toDraft())
    })
  }

  return (
    <form onSubmit={submit} aria-label={label} className="flex flex-col gap-2 rounded-[10px] border border-line p-2">
      <div className="grid grid-cols-2 gap-2 md:grid-cols-4">
        {TEXT.map(([key, name, max]) => (
          <input
            key={key}
            aria-label={`${name} · ${label}`}
            placeholder={name}
            maxLength={max}
            value={draft[key]}
            onChange={(e) => setDraft((d) => ({ ...d, [key]: e.target.value }))}
            className="min-h-11 min-w-0 rounded-[8px] border border-line-input bg-surface px-2 text-[14px] text-ink md:min-h-9"
          />
        ))}
        {MEDIA.map(([key, name, accept, upload]) => (
          <div key={key} className="flex min-w-0 items-center gap-1">
            <input
              aria-label={`${name} (mã media) · ${label}`}
              placeholder={`${name}: M…`}
              value={draft[key]}
              onChange={(e) => setDraft((d) => ({ ...d, [key]: e.target.value }))}
              className="min-h-11 w-full min-w-0 rounded-[8px] border border-line-input bg-surface px-2 text-[14px] text-ink md:min-h-9"
            />
            <label className="shrink-0 cursor-pointer rounded-[8px] border border-line px-2 py-2 text-[12px] font-bold text-ink focus-within:outline-2 focus-within:outline-brand">
              Tải
              <input
                type="file"
                accept={accept}
                aria-label={`Tải ${name.toLowerCase()} · ${label}`}
                className="sr-only"
                disabled={busy}
                onChange={(e) => {
                  const file = e.target.files?.[0]
                  e.target.value = ''
                  if (file) void run(async () => {
                    const uploaded = await upload(file)
                    setDraft((d) => ({ ...d, [key]: `M${uploaded.id}` }))
                  })
                }}
              />
            </label>
          </div>
        ))}
      </div>
      {note && <p className="text-xs text-ink-secondary">{note}</p>}
      {error && <p role="alert" className="text-xs font-bold text-danger-fg">{error}</p>}
      <div className="flex flex-wrap items-center justify-end gap-2">
        {onMove && (
          <>
            <IconButton aria-label={`Đưa ${label} lên`} icon={staffIcon.chevronUp} disabled={busy || first} onClick={() => onMove(-1)} />
            <IconButton aria-label={`Đưa ${label} xuống`} icon={staffIcon.chevronDown} disabled={busy || last} onClick={() => onMove(1)} />
          </>
        )}
        {onDelete && <DeleteButton label={label} pending={busy} onConfirm={onDelete} />}
        <Button type="submit" variant={card ? 'secondary' : 'primary'} disabled={busy || !draft.word.trim() || (!!card && !dirty)}>
          {card ? 'Lưu thẻ' : 'Thêm thẻ'}
        </Button>
      </div>
    </form>
  )
}
