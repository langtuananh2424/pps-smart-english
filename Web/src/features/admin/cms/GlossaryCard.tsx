import { useId, useState } from 'react'
import { Button, Card, Field, Status, staffIcon } from '../../../components/staff'
import { Loading, RetryError, WriteError } from '../ui'
import { cmsWrites, searchDictionary, useCmsWrite, useGlossary, type DictionaryHit, type GlossaryBody, type GlossaryItem } from './api'
import { toIpa } from '../../pronunciation/ipa'
import { DeleteButton } from './DeleteButton'
import { IpaPreview } from './IpaPreview'
import { staffLabelCls } from './ui'

const blank = { phrase: '', partOfSpeech: '', meaningVi: '', example: '', phones: '' }

// Chuẩn hóa chuỗi âm người nhập: một dấu cách giữa các âm, không đổi hoa thường (token IPA, D-242). Máy chủ vẫn kiểm từng âm.
const normalizePhones = (s: string) => s.normalize('NFC').trim().replace(/\s+/g, ' ')

// Tạo mới: để trống thì không gửi (máy chủ tự lấy từ từ điển, D-242). Sửa: chỉ gửi khi đổi; xóa trắng gửi "" để máy chủ tính lại.
function glossaryBody(v: typeof blank, source: 'MANUAL' | 'WIKTIONARY', item?: GlossaryItem): GlossaryBody {
  const { phones, ...rest } = v
  const next = normalizePhones(phones)
  const body: GlossaryBody = { ...rest, source }
  if (item ? next !== (item.phones ?? '') : next !== '') body.phones = next
  return body
}

function GlossaryForm({ item, onSave, onCancel }: { item?: GlossaryItem; onSave: (b: GlossaryBody) => Promise<unknown>; onCancel?: () => void }) {
  const uid = useId()
  const [v, setV] = useState(
    item ? { phrase: item.phrase, partOfSpeech: item.partOfSpeech ?? '', meaningVi: item.meaningVi, example: item.example ?? '', phones: item.phones ?? '' } : blank,
  )
  const [source, setSource] = useState<'MANUAL' | 'WIKTIONARY'>(item?.source ?? 'MANUAL')
  const [hits, setHits] = useState<DictionaryHit[] | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [busy, setBusy] = useState(false)
  const set = (k: keyof typeof blank, manual = false) => (e: { target: { value: string } }) => {
    setV((o) => ({ ...o, [k]: e.target.value }))
    if (manual) setSource('MANUAL') // tự sửa nghĩa thì không còn là nghĩa lấy từ từ điển
  }
  const suggest = async () => {
    setError(null)
    try {
      setHits(await searchDictionary(v.phrase.trim()))
    } catch (e) {
      setError(e)
    }
  }
  const pick = (h: DictionaryHit) => {
    setV((o) => ({ ...o, partOfSpeech: h.partOfSpeech ?? '', meaningVi: h.meaningVi, example: h.example ?? '' }))
    setSource('WIKTIONARY')
    setHits(null)
  }
  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (busy) return
    setError(null)
    setBusy(true)
    try {
      await onSave(glossaryBody(v, source, item))
      if (!item) {
        setV(blank)
        setSource('MANUAL')
      }
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }
  const field = (k: keyof typeof blank, label: string, extra: { max: number; manual?: boolean; hint?: string }) => (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={`${uid}-${k}`} className={staffLabelCls}>
        {label}
      </label>
      <Field id={`${uid}-${k}`} value={v[k]} maxLength={extra.max} onChange={set(k, extra.manual)} aria-describedby={extra.hint ? `${uid}-${k}-hint` : undefined} />
      {extra.hint && (
        <p id={`${uid}-${k}-hint`} className="text-[13px] text-ink-secondary">
          {extra.hint}
        </p>
      )}
    </div>
  )
  return (
    <form onSubmit={submit} aria-label={item ? 'Sửa mục giải nghĩa' : 'Thêm mục giải nghĩa'} className="flex flex-col gap-3 rounded-[8px] border border-line bg-page p-3">
      {field('phrase', 'Từ hoặc cụm từ', { max: 100 })}
      <div className="flex flex-wrap items-center gap-2">
        <Button disabled={!v.phrase.trim()} onClick={suggest}>
          Gợi ý nghĩa
        </Button>
        {hits?.length === 0 && <span className="text-[13px] text-ink-secondary">Không có gợi ý.</span>}
      </div>
      {hits && hits.length > 0 && (
        <ul aria-label="Gợi ý từ từ điển" className="flex flex-col gap-1">
          {hits.map((h, i) => (
            <li key={i}>
              <button type="button" onClick={() => pick(h)} className="min-h-11 w-full rounded-[8px] border border-line bg-surface px-3 text-left text-[13px] font-bold text-ink hover:bg-page">
                {h.word}
                {h.partOfSpeech ? ` (${h.partOfSpeech})` : ''} · {h.meaningVi}
              </button>
            </li>
          ))}
        </ul>
      )}
      {field('partOfSpeech', 'Từ loại', { max: 30 })}
      {field('meaningVi', 'Nghĩa tiếng Việt', { max: 500, manual: true })}
      {field('example', 'Ví dụ', { max: 500 })}
      {field('phones', 'Chuỗi âm chấm điểm (IPA)', { max: 400, hint: 'Để trống để tự lấy từ từ điển. Âm IPA giọng Mỹ theo espeak, cách nhau dấu cách. Ví dụ: k æ t, h ə l oʊ.' })}
      <IpaPreview typed={v.phones} saved={item} />
      {error != null && <WriteError error={error} />}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" disabled={busy}>
          {item ? 'Lưu mục' : 'Thêm mục'}
        </Button>
        {onCancel && <Button onClick={onCancel}>Hủy</Button>}
      </div>
    </form>
  )
}

function Item({ item }: { item: GlossaryItem }) {
  const [editing, setEditing] = useState(false)
  const patch = useCmsWrite((b: GlossaryBody) => cmsWrites.patchGlossary(item.id, b))
  const del = useCmsWrite(() => cmsWrites.deleteGlossary(item.id))
  if (editing)
    return (
      <GlossaryForm
        item={item}
        onSave={async (b) => {
          await patch.mutateAsync(b)
          setEditing(false)
        }}
        onCancel={() => setEditing(false)}
      />
    )
  return (
    <li className="flex flex-col gap-2 rounded-[8px] border border-line bg-surface p-3 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex min-w-0 flex-col gap-0.5">
        <span className="break-words font-extrabold text-ink">
          {item.phrase}
          {item.partOfSpeech && <span className="font-semibold text-ink-secondary"> ({item.partOfSpeech})</span>}
          {item.source === 'WIKTIONARY' && <span className="ml-2"><Status>Wiktionary</Status></span>}
        </span>
        <span className="break-words font-semibold text-ink">{item.meaningVi}</span>
        {item.example && <span className="break-words text-[13px] text-ink-secondary">{item.example}</span>}
        <span className="break-words text-[13px] text-ink-secondary">
          {item.phones ? `Phiên âm: /${toIpa(item.phones, item.stressedPhones) ?? item.phones}/ · Âm chấm điểm: ${item.phones}` : 'Chưa có phiên âm, học viên chưa luyện phát âm được từ này'}
        </span>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button aria-label={`Sửa ${item.phrase}`} onClick={() => setEditing(true)}>
          Sửa
        </Button>
        <DeleteButton label={item.phrase} pending={del.isPending} onConfirm={() => del.mutate(undefined)} />
      </div>
      {del.isError && <WriteError error={del.error} onRetry={() => del.reset()} />}
    </li>
  )
}

// FR-LMS-02, D-173, D-175: từ vựng và giải nghĩa gắn với phụ đề video (tùy chọn, thu gọn mặc định).
export function GlossaryCard({ lessonId }: { lessonId: number }) {
  const [adding, setAdding] = useState(false)
  const q = useGlossary(lessonId)
  const add = useCmsWrite((b: GlossaryBody) => cmsWrites.addGlossary(lessonId, b))
  return (
    <Card
      title="Từ vựng"
      action={
        !adding && (
          <Button icon={staffIcon.plus} onClick={() => setAdding(true)}>
            Thêm từ vựng
          </Button>
        )
      }
    >
      <div className="flex flex-col gap-3">
      <p className="text-[13px] text-ink-secondary">
        Các từ hoặc cụm từ xuất hiện trong phụ đề video để học viên chạm vào tạm dừng và xem nghĩa (có thể bỏ qua nếu không dùng).
      </p>
      {q.isPending ? (
        <Loading />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} />
      ) : (
        <>
          {q.data.length === 0 ? (
            !adding && <p className="text-[13px] text-ink-secondary">Chưa có mục nào.</p>
          ) : (
            <ul className="grid gap-2 lg:grid-cols-2">
              {q.data.map((g) => (
                <Item key={g.id} item={g} />
              ))}
            </ul>
          )}
        </>
      )}
      {adding && <GlossaryForm onSave={(b) => add.mutateAsync(b)} onCancel={() => setAdding(false)} />}
      </div>
    </Card>
  )
}
