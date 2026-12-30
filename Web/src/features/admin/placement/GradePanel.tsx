import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { Button, Card, Field, Label, Select, Textarea } from '../../../components/staff'
import { formatBand } from '../../courses/format'
import { percentLevel } from '../../placement/labels'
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
  cefr: boolean // D-268: đề CEFR nhập %, IELTS chọn band
  claim: () => Promise<unknown>
  release: () => Promise<unknown>
  grade: (body: GradeBody) => Promise<unknown>
  onDirty: (id: 'viet' | 'noi', dirty: boolean) => void
  children: ReactNode
}

// FR-ADM-06 (D-262): một kỹ năng chấm tay, có người giữ, bản nháp và lỗi riêng.
export function GradePanel({ id, label, part, cefr, claim, release, grade, onDirty, children }: GradePanelProps) {
  const write = usePlacementWrite()
  const releasing = usePlacementWrite()
  const claiming = usePlacementWrite()
  // null = chưa sửa, hiện theo máy chủ; có chữ đang gõ thì tự làm mới không ghi đè.
  const [draft, setDraft] = useState<{ score: string; comment: string } | null>(null)
  const [scoreError, setScoreError] = useState('')
  const score = cefr ? part.percent : part.band
  const scoreText = score == null ? null : cefr ? percentLevel(score, part.level) : `Band ${formatBand(score)}`
  const saved = { score: score != null ? String(score) : '', comment: part.comment ?? '' }
  const value = draft ?? saved
  const dirty = !!draft && (draft.score !== saved.score || draft.comment !== saved.comment)
  useEffect(() => onDirty(id, dirty), [id, dirty, onDirty])
  const edit = (p: Partial<typeof saved>) => {
    write.reset()
    setDraft({ ...value, ...p })
  }
  const errors = detailsOf(write.error)
  const busy = write.isPending || releasing.isPending
  const scoreMsg = scoreError || ((cefr ? errors.percent : errors.band) as string | undefined)
  const submit = (e: FormEvent) => {
    e.preventDefault()
    const n = Number(value.score)
    if (cefr ? !/^\d+$/.test(value.score) || n > 100 : value.score === '') return setScoreError(cefr ? 'Nhập số nguyên 0–100' : 'Chọn band')
    setScoreError('')
    // mutateAsync: invalidate chạy xong mới bỏ bản nháp, không nháy về giá trị cũ.
    write.mutateAsync(() => grade({ ...(cefr ? { percent: n } : { band: n }), comment: value.comment })).then(() => setDraft(null), () => {})
  }

  return (
    <section id={id} aria-label={`Phần ${label}`} className="flex scroll-mt-20 flex-col gap-3">
      <header className="flex flex-wrap items-center gap-3">
        <h2 className="text-[20px] font-extrabold text-ink">{label}</h2>
        <GradeState row={part} />
        <span className="ml-auto flex gap-2">
          {!part.holder && (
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
              <Label htmlFor={`g-${id}-score`}>{cefr ? 'Điểm (%)' : 'Band'}</Label>
              {cefr ? (
                <Field id={`g-${id}-score`} type="number" min={0} max={100} step={1} value={value.score} disabled={busy} onChange={(e) => edit({ score: e.target.value })} aria-invalid={!!scoreMsg} aria-describedby={scoreMsg ? `g-${id}-score-err` : undefined} />
              ) : (
                <Select id={`g-${id}-score`} value={value.score} disabled={busy} onChange={(e) => edit({ score: e.target.value })} aria-invalid={!!scoreMsg} aria-describedby={scoreMsg ? `g-${id}-score-err` : undefined}>
                  <option value="">Chọn band</option>
                  {BANDS.map((b) => <option key={b} value={b}>{formatBand(b)}</option>)}
                </Select>
              )}
              <FieldError id={`g-${id}-score-err`} message={scoreMsg} />
              {cefr && !dirty && scoreText && <p className="text-[13px] font-bold text-ink">{scoreText}</p>}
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
        ) : scoreText ? (
          <div className="flex flex-col gap-2">
            <p className="text-[15px] font-bold text-ink">{scoreText}</p>
            {part.comment && <p className="whitespace-pre-wrap break-words text-[14px] text-ink">{part.comment}</p>}
          </div>
        ) : (
          <p className="text-[13px] font-semibold text-ink-secondary">{part.holder ? 'Chưa có điểm.' : 'Nhận chấm để nhập điểm.'}</p>
        )}
      </Card>
    </section>
  )
}
