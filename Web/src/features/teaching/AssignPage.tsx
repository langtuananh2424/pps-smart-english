import { useState } from 'react'
import { useNavigate } from 'react-router'
import cam from '../../assets/cam-chao.png'
import { ApiError } from '../../lib/api'
import { Button, ButtonLink, Card, Field, KeyValue, PageHeader } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { useAssignable, useClassDetail, useCreateAssignment, type AsgMode } from './api'
import { ASG_MODE_LABEL, base, classPath, localToIso } from './format'
import type { Picked } from './pick'
import { PickStep } from './PickStep'
import { Recipients, toggled, type Scope } from './Recipients'
import { countsSummary, thresholdBody, thresholdOk, thresholdSummary, type Threshold } from './threshold'
import { ThresholdFields } from './ThresholdFields'
import { Gate, Labeled, useNum } from './ui'

type Step = 1 | 2 | 3
// Trường lỗi của backend (details) quay về bước chứa nó.
const STEP_OF: Record<string, Step> = { bankId: 1, questionId: 1, dueAt: 2, studentIds: 2, mode: 2 }
// Khóa lỗi ngưỡng có thể là forcedListening.passPctTotal, groupThresholds...; đều ở bước 2.
const stepOf = (key: string): Step | undefined => STEP_OF[key] ?? (/^forcedListening|^(passPctTotal|groupThresholds|playLimit|hintEveryN|wrongThreshold)/.test(key) ? 2 : undefined)

// Màn "Chưa thể giao bài" (Figma 480:13755): 409 assignment_duplicate hoặc 400 validation.
function Blocked({ error, onEdit }: { error: ApiError; onEdit: () => void }) {
  const items = error.details && typeof error.details === 'object' ? Object.values(error.details).filter((v): v is string => typeof v === 'string') : []
  return (
    <section role="alert" className="mx-auto mt-4 flex w-full max-w-[420px] flex-col items-center gap-3 rounded-[12px] border border-line bg-surface p-6 text-center">
      <img src={cam} alt="" className="size-24 rounded-full bg-danger-bg object-contain" />
      <h2 className="text-[18px] font-extrabold text-ink">Chưa thể giao bài</h2>
      <p className="font-semibold text-ink-secondary">{error.message}</p>
      {items.length > 0 && <ul className="list-disc text-left font-semibold text-ink-secondary">{items.map((m) => <li key={m}>{m}</li>)}</ul>}
      <Button variant="primary" onClick={onEdit}>Chỉnh sửa</Button>
    </section>
  )
}

// #61, FR-ASG-01: giao bài 3 bước (chọn bài, người nhận và hạn, xác nhận).
export function AssignPage() {
  const classId = useNum('classId')
  const nav = useNavigate()
  const tree = useAssignable(classId)
  const detail = useClassDetail(classId)
  const create = useCreateAssignment(classId)
  const [step, setStep] = useState<Step>(1)
  const [pick, setPick] = useState<Picked | null>(null)
  const [scope, setScope] = useState<Scope>('ALL')
  const [picked, setPicked] = useState(new Set<number>())
  const [date, setDate] = useState('')
  const [time, setTime] = useState('23:59')
  const [chosen, setChosen] = useState<AsgMode>('PRACTICE')
  const [blocked, setBlocked] = useState<ApiError | null>(null)
  const [thr, setThr] = useState<Threshold | null>(null)
  const isBank = pick?.bankId != null
  // Bộ thi chỉ giao ở chế độ Thi (backend chặn Luyện tập); bộ luyện tập cho chọn.
  const examBank = pick?.kind === 'EXAM'
  const mode: AsgMode = examBank ? 'EXAM' : chosen
  const members = detail.data?.members ?? []
  const forced = isBank && !!pick?.forced
  const stepOk = step === 1 ? !!pick : !!date && !!time && (scope === 'ALL' || picked.size > 0) && (!forced || (!!thr && thresholdOk(thr)))

  const submit = () => {
    if (!pick) return
    create.mutate(
      { bankId: pick.bankId, questionId: pick.questionId, dueAt: localToIso(`${date}T${time}`), studentIds: scope === 'ALL' ? [] : [...picked], mode: isBank ? mode : undefined, forcedListening: forced && thr ? thresholdBody(thr) : undefined },
      {
        onSuccess: (a) => nav(classPath(classId, `/bai-giao/${a.id}`)),
        onError: (e) => e instanceof ApiError && (e.status === 400 || e.code === 'assignment_duplicate' || e.code === 'threshold_conflict') && setBlocked(e),
      },
    )
  }
  const edit = () => {
    const field = blocked?.details && typeof blocked.details === 'object' ? Object.keys(blocked.details).find((k) => stepOf(k)) : undefined
    setStep(field ? stepOf(field)! : blocked?.code === 'assignment_duplicate' ? 1 : 2)
    setBlocked(null)
    create.reset()
  }
  const due = date && time ? new Date(`${date}T${time}`).toLocaleString('vi-VN') : ''

  return (
    <>
      <PageHeader
        title="Giao bài"
        subtitle={blocked ? 'Kiểm tra dữ liệu trước khi giao' : `Bước ${step}/3 · ${['Chọn bài đã xuất bản trong khóa', 'Người nhận và hạn nộp', 'Kiểm tra trước khi thông báo cho học viên'][step - 1]}`}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: detail.data?.info.name ?? 'Lớp', to: classPath(classId) }, { label: 'Giao bài' }]}
      />
      {blocked ? (
        <Blocked error={blocked} onEdit={edit} />
      ) : (
        <>
          {step === 1 && <Gate q={tree}>{(t) => <PickStep tree={t} pick={pick} onPick={(p) => { if (p.key !== pick?.key) setThr(null); setPick(p) }} />}</Gate>}
          {step === 2 && (
            <Card title="Người nhận và hạn nộp">
              <div className="flex flex-col gap-4">
                <Recipients members={members} scope={scope} onScope={setScope} selected={picked} onToggle={(id) => setPicked((s) => toggled(s, id))} />
                <div className="grid gap-3 sm:grid-cols-2">
                  <Labeled id="due-date" label="Hạn nộp (ngày)">
                    <Field id="due-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
                  </Labeled>
                  <Labeled id="due-time" label="Hạn nộp (giờ)">
                    <Field id="due-time" type="time" value={time} onChange={(e) => setTime(e.target.value)} />
                  </Labeled>
                </div>
                {forced && pick?.bankId != null && <ThresholdFields key={pick.bankId} classId={classId} bankId={pick.bankId} value={thr} onChange={setThr} />}
                {isBank && (
                  <fieldset className="flex flex-col gap-1">
                    <legend className="mb-1 text-xs font-bold text-ink-secondary">Chế độ</legend>
                    {(['PRACTICE', 'EXAM'] as const).map((m) => (
                      <label key={m} className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
                        <input type="radio" name="mode" checked={mode === m} disabled={examBank && m === 'PRACTICE'} onChange={() => setChosen(m)} className="size-4 accent-brand-strong" />
                        {ASG_MODE_LABEL[m]}
                      </label>
                    ))}
                  </fieldset>
                )}
              </div>
            </Card>
          )}
          {step === 3 && pick && (
            <Card title="Xác nhận giao bài">
              <div className="flex flex-col gap-3">
                <KeyValue
                  items={[
                    { label: 'Bài', value: pick.title },
                    { label: 'Người nhận', value: scope === 'ALL' ? 'Cả lớp' : `${picked.size} học viên` },
                    { label: 'Hạn nộp', value: due },
                    ...(isBank ? [{ label: 'Chế độ', value: ASG_MODE_LABEL[mode] }] : []),
                    ...(forced && thr ? [{ label: 'Ngưỡng đạt', value: thresholdSummary(thr) }, ...countsSummary(thr)] : []),
                  ]}
                />
                <div className="rounded-[8px] bg-subtle p-3 text-[13px] text-ink-secondary">
                  <p className="font-bold text-ink">Bài thuộc Unit đang khóa</p>
                  <p>Chỉ bài được giao sẽ mở cho người nhận.</p>
                </div>
                {create.isError && !blocked && <WriteError error={create.error} onRetry={submit} />}
              </div>
            </Card>
          )}
          <div className="flex flex-wrap justify-end gap-2">
            <ButtonLink to={classPath(classId)} variant="ghost">Hủy</ButtonLink>
            {step > 1 && <Button onClick={() => setStep((s) => (s - 1) as Step)}>Quay lại</Button>}
            {step < 3 ? (
              <Button variant="primary" disabled={!stepOk} onClick={() => setStep((s) => (s + 1) as Step)}>{step === 1 ? 'Tiếp tục' : 'Xem lại'}</Button>
            ) : (
              <Button variant="primary" disabled={create.isPending} onClick={submit}>Giao bài</Button>
            )}
          </div>
        </>
      )}
    </>
  )
}
