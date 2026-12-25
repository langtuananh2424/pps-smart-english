import { useEffect, useState, type FormEvent } from 'react'
import { useBlocker, useParams } from 'react-router'
import { Button, Card, KeyValue, Label, PageHeader, Select, Textarea } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { formatBand } from '../../courses/format'
import { GroupPassage } from '../../practice/GroupPassage'
import { PromptText, QuestionMediaList } from '../../practice/QuestionStem'
import type { BankGroup } from '../../practice/types'
import { confirmDiscard, FieldError } from '../AdminDialog'
import { SKILL_LABEL } from '../cms/exams/api'
import { detailsOf } from '../cms/questions/util'
import { Loading, RetryError, WriteError } from '../ui'
import { placementWrites, useGradingDetail, usePlacementWrite, type GradingDetail, type WritingQuestion } from './api'
import { NO_NAME, scoreText } from './cells'
import { GradeState } from './GradingPage'
import { vnFull } from './vnTime'

const LIST_CRUMB = { label: 'Chấm đầu vào', to: '/quan-tri/dau-vao/cham' }
const BANDS = Array.from({ length: 19 }, (_, i) => i / 2)

// Bài viết là chữ thuần do người làm nhập: chỉ render bằng React, giữ xuống dòng.
function Answer({ q, group, no }: { q: WritingQuestion; group?: BankGroup; no: number }) {
  return (
    <Card title={`Bài ${no}`}>
      <div className="grid gap-4 md:grid-cols-2">
        <section aria-label={`Đề bài ${no}`} className="flex min-w-0 flex-col gap-2 text-[14px] text-ink">
          {group?.instruction && <p className="whitespace-pre-wrap break-words">{group.instruction}</p>}
          {group?.passageHtml && <GroupPassage group={group} />}
          {q.instruction && <p className="whitespace-pre-wrap break-words">{q.instruction}</p>}
          {!q.prompt && !q.promptHtml && !q.payload && <p className="text-ink-muted">Câu này đã bị gỡ khỏi đề.</p>}
          <PromptText question={q} />
          {q.payload?.task && <p className="whitespace-pre-wrap break-words">{q.payload.task}</p>}
          <QuestionMediaList question={q} />
        </section>
        <section aria-label={`Bài viết ${no}`} className="flex min-w-0 flex-col gap-2 rounded-[8px] bg-page p-3">
          <p className="text-[13px] font-bold text-ink-secondary">
            {q.wordCount} từ{q.payload?.requiredWords ? ` (yêu cầu ${q.payload.requiredWords})` : ''}
          </p>
          <p className="whitespace-pre-wrap break-words text-[15px] leading-6 text-ink">{q.text || <em className="text-ink-muted">Để trống</em>}</p>
        </section>
      </div>
    </Card>
  )
}

function Grading({ data: d }: { data: GradingDetail }) {
  const write = usePlacementWrite()
  const release = usePlacementWrite()
  const claim = usePlacementWrite()
  // Đề và bài nộp không đổi: giữ bản đầu để tự làm mới không đổi URL ảnh ký sẵn.
  const [{ questions, groups }] = useState(d.writing)
  // null = chưa sửa, hiện theo máy chủ; có chữ đang gõ thì tự làm mới không ghi đè.
  const [draft, setDraft] = useState<{ band: string; comment: string } | null>(null)
  const [bandError, setBandError] = useState('')
  const saved = { band: d.band != null ? String(d.band) : '', comment: d.comment ?? '' }
  const value = draft ?? saved
  const dirty = !!draft && (draft.band !== saved.band || draft.comment !== saved.comment)
  const edit = (p: Partial<typeof saved>) => {
    write.reset()
    setDraft({ ...value, ...p })
  }

  const blocker = useBlocker(({ currentLocation, nextLocation }) => currentLocation.pathname !== nextLocation.pathname && !confirmDiscard(dirty, 'Rời trang? Điểm và nhận xét chưa lưu sẽ mất.'))
  useEffect(() => {
    if (blocker.state === 'blocked') blocker.reset()
  }, [blocker])
  useEffect(() => {
    if (!dirty) return
    const warn = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])

  const errors = detailsOf(write.error)
  const busy = write.isPending || release.isPending
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (value.band === '') return setBandError('Chọn band')
    setBandError('')
    // mutateAsync: invalidate chạy xong mới bỏ bản nháp, không nháy về giá trị cũ.
    write.mutateAsync(() => placementWrites.grade(d.attemptId, { band: Number(value.band), comment: value.comment })).then(() => setDraft(null), () => {})
  }
  const name = d.fullName || NO_NAME
  const bandMsg = bandError || (errors.band as string | undefined)

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: name }]}
        title={name}
        status={<GradeState row={d} />}
        actions={
          <>
            {!d.holder && (
              <Button variant="primary" disabled={claim.isPending} onClick={() => claim.mutate(() => placementWrites.claim(d.attemptId))}>
                Nhận chấm
              </Button>
            )}
            {d.holder && d.canRelease && (
              <Button
                disabled={busy}
                onClick={() => {
                  if (!confirmDiscard(dirty, 'Nhả bài? Phần chưa lưu sẽ mất.')) return
                  release.mutate(() => placementWrites.release(d.attemptId), { onSuccess: () => setDraft(null) })
                }}
              >
                Nhả bài
              </Button>
            )}
          </>
        }
      />
      {claim.isError && <WriteError error={claim.error} />}
      {release.isError && <WriteError error={release.error} />}
      {d.holder && !d.mine && (
        <p role="status" className="rounded-[8px] bg-reward-bg px-3 py-2 text-[13px] font-bold text-reward-fg">
          {d.holder.name} đang giữ bài này.{dirty ? ' Phần bạn gõ chưa lưu.' : ''}
        </p>
      )}
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Số điện thoại', value: d.phone ? <a href={`tel:${d.phone}`} className="text-brand-strong underline">{d.phone}</a> : '—' },
            { label: 'Đề', value: d.testTitle },
            { label: 'Ca', value: vnFull(d.sessionStartsAt) },
            { label: 'Nộp lúc', value: vnFull(d.submittedAt) },
            ...Object.entries(d.skills ?? {}).map(([skill, s]) => ({ label: SKILL_LABEL[skill] ?? skill, value: scoreText(s.band, s.level) })),
          ]}
        />
      </Card>
      {questions.map((q, i) => <Answer key={q.id} q={q} group={groups?.find((g) => g.id === q.groupId)} no={i + 1} />)}
      <Card title="Điểm Viết">
        {d.mine || dirty ? (
          <form noValidate onSubmit={submit} aria-label="Điểm Viết" className="flex flex-col gap-4">
            <div className="flex flex-col gap-1.5 sm:w-44">
              <Label htmlFor="g-band">Band</Label>
              <Select id="g-band" value={value.band} disabled={busy} onChange={(e) => edit({ band: e.target.value })} aria-invalid={!!bandMsg} aria-describedby={bandMsg ? 'g-band-err' : undefined}>
                <option value="">Chọn band</option>
                {BANDS.map((b) => <option key={b} value={b}>{formatBand(b)}</option>)}
              </Select>
              <FieldError id="g-band-err" message={bandMsg} />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="g-comment">Nhận xét</Label>
              <Textarea id="g-comment" rows={6} maxLength={5000} value={value.comment} disabled={busy} onChange={(e) => edit({ comment: e.target.value })} aria-invalid={!!errors.comment} aria-describedby={errors.comment ? 'g-comment-err' : undefined} />
              <FieldError id="g-comment-err" message={errors.comment as string | undefined} />
            </div>
            {write.isError && <WriteError error={write.error} hideDetails />}
            {write.isSuccess && <p role="status" className="text-[13px] font-bold text-success-fg">Đã lưu.</p>}
            <Button type="submit" variant="primary" className="self-start" disabled={busy || !d.mine}>
              Lưu điểm
            </Button>
          </form>
        ) : d.band != null ? (
          <div className="flex flex-col gap-2">
            <p className="text-[15px] font-bold text-ink">Band {formatBand(d.band)}</p>
            {d.comment && <p className="whitespace-pre-wrap break-words text-[14px] text-ink">{d.comment}</p>}
          </div>
        ) : (
          <p className="text-[13px] font-semibold text-ink-secondary">{d.holder ? 'Chưa có điểm.' : 'Nhận chấm để nhập điểm.'}</p>
        )}
      </Card>
    </>
  )
}

export function PlacementGradingDetailPage() {
  const { id = '' } = useParams()
  const q = useGradingDetail(id)
  // Lỗi khi tự làm mới vẫn giữ màn đang chấm, không mất chữ đã gõ.
  if (q.data) return <Grading key={q.data.attemptId} data={q.data} />
  if (q.isPending) return <Loading text="Đang tải bài viết…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Chấm đầu vào" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy bài.</p>
      </>
    )
  }
  return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải bài viết" />
}
