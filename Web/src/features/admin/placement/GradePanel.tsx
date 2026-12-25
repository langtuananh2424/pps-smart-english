import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { Button, Card, Label, Select, Textarea } from '../../../components/staff'
import { formatBand } from '../../courses/format'
import { confirmDiscard, FieldError } from '../AdminDialog'
import { detailsOf } from '../cms/questions/util'
import { WriteError } from '../ui'
import { usePlacementWrite, type GradeBody, type PartState } from './api'
import { GradeState } from './GradingPage'

const BANDS = Array.from({ length: 19 }, (_, i) => i / 2)

export interface GradePanelProps {
  id: 'viet' | 'noi'
  label: 'Viết' | 'Nói'
  part: PartState
  canClaim?: boolean
  absent?: boolean
  claim: () => Promise<unknown>
  release: () => Promise<unknown>
  grade: (body: GradeBody) => Promise<unknown>
  onDirty: (id: 'viet' | 'noi', dirty: boolean) => void
  children: ReactNode
}

// FR-ADM-06 (D-262): một kỹ năng chấm tay, có người giữ, bản nháp và lỗi riêng.
export function GradePanel({ id, label, part, canClaim = true, absent, claim, release, grade, onDirty, children }: GradePanelProps) {
  const write = usePlacementWrite()
  const releasing = usePlacementWrite()
  const claiming = usePlacementWrite()
  // null = chưa sửa, hiện theo máy chủ; có chữ đang gõ thì tự làm mới không ghi đè.
  const [draft, setDraft] = useState<{ band: string; comment: string } | null>(null)
  const [bandError, setBandError] = useState('')
  const saved = { band: part.band != null ? String(part.band) : '', comment: part.comment ?? '' }
  const value = draft ?? saved
  const dirty = !!draft && (draft.band !== saved.band || draft.comment !== saved.comment)
  useEffect(() => onDirty(id, dirty), [id, dirty, onDirty])
  const edit = (p: Partial<typeof saved>) => {
    write.reset()
    setDraft({ ...value, ...p })
  }
  const errors = detailsOf(write.error)
  const busy = write.isPending || releasing.isPending
  const bandMsg = bandError || (errors.band as string | undefined)
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (value.band === '') return setBandError('Chọn band')
    setBandError('')
    // mutateAsync: invalidate chạy xong mới bỏ bản nháp, không nháy về giá trị cũ.
    write.mutateAsync(() => grade({ band: Number(value.band), comment: value.comment })).then(() => setDraft(null), () => {})
  }

  return (
    <section id={id} aria-label={`Phần ${label}`} className="flex scroll-mt-20 flex-col gap-3">
      <header className="flex flex-wrap items-center gap-3">
        <h2 className="text-[20px] font-extrabold text-ink">{label}</h2>
        <GradeState row={part} absent={absent} />
        <span className="ml-auto flex gap-2">
          {!part.holder && canClaim && (
            <Button variant="primary" disabled={claiming.isPending} onClick={() => claiming.mutate(claim)}>
              Nhận chấm
            </Button>
          )}
          {part.holder && part.canRelease && (
            <Button
              disabled={busy}
              onClick={() => {
                if (!confirmDiscard(dirty, 'Nhả bài? Phần chưa lưu sẽ mất.')) return
                releasing.mutate(release, { onSuccess: () => setDraft(null) })
              }}
            >
              Nhả bài
            </Button>
          )}
        </span>
      </header>
      {claiming.isError && <WriteError error={claiming.error} />}
      {releasing.isError && <WriteError error={releasing.error} />}
      {part.holder && !part.mine && (
        <p role="status" className="rounded-[8px] bg-reward-bg px-3 py-2 text-[13px] font-bold text-reward-fg">
          {part.holder.name} đang giữ bài này.{dirty ? ' Phần bạn gõ chưa lưu.' : ''}
        </p>
      )}
      {children}
      <Card title={`Điểm ${label}`}>
        {part.mine || dirty ? (
          <form noValidate onSubmit={submit} aria-label={`Điểm ${label}`} className="flex flex-col gap-4">
            <div className="flex flex-col gap-1.5 sm:w-44">
              <Label htmlFor={`g-${id}-band`}>Band</Label>
              <Select id={`g-${id}-band`} value={value.band} disabled={busy} onChange={(e) => edit({ band: e.target.value })} aria-invalid={!!bandMsg} aria-describedby={bandMsg ? `g-${id}-band-err` : undefined}>
                <option value="">Chọn band</option>
                {BANDS.map((b) => <option key={b} value={b}>{formatBand(b)}</option>)}
              </Select>
              <FieldError id={`g-${id}-band-err`} message={bandMsg} />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor={`g-${id}-comment`}>Nhận xét</Label>
              <Textarea id={`g-${id}-comment`} rows={5} maxLength={5000} value={value.comment} disabled={busy} onChange={(e) => edit({ comment: e.target.value })} aria-invalid={!!errors.comment} aria-describedby={errors.comment ? `g-${id}-comment-err` : undefined} />
              <FieldError id={`g-${id}-comment-err`} message={errors.comment as string | undefined} />
            </div>
            {write.isError && <WriteError error={write.error} hideDetails />}
            {write.isSuccess && <p role="status" className="text-[13px] font-bold text-success-fg">Đã lưu.</p>}
            <Button type="submit" variant="primary" className="self-start" disabled={busy || !part.mine}>
              Lưu điểm
            </Button>
          </form>
        ) : part.band != null ? (
          <div className="flex flex-col gap-2">
            <p className="text-[15px] font-bold text-ink">Band {formatBand(part.band)}</p>
            {part.comment && <p className="whitespace-pre-wrap break-words text-[14px] text-ink">{part.comment}</p>}
          </div>
        ) : (
          <p className="text-[13px] font-semibold text-ink-secondary">{part.holder || !canClaim ? 'Chưa có điểm.' : 'Nhận chấm để nhập điểm.'}</p>
        )}
      </Card>
    </section>
  )
}
