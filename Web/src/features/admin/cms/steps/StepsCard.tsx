import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Button, Card } from '../../../../components/staff'
import { api, ApiError } from '../../../../lib/api'
import { LeaveGuard } from '../../../practice/LeaveGuard'
import { LessonSteps } from '../../../lessonSteps/LessonSteps'
import { STEP_TYPES, stepLabel, type Content, type StepType } from '../../../lessonSteps/types'
import { Loading, RetryError, WriteError } from '../../ui'
import { useCmsWrite, type LessonView } from '../api'
import { useDirtyReport } from '../questions/dirty'
import { duplicateStep, newId, newStep, previewData, previewGateway, type DraftStep } from './draft'
import { input, small, UploadingContext } from './fields'
import { StepEditor } from './StepEditor'

interface StepsView {
  version: number
  steps: { id: number; type: StepType; content: Content; complete: boolean }[]
  audioUrls: Record<string, string>
}

const path = (lessonId: number) => `/admin/cms/lessons/${lessonId}/steps`

function Editor({ lesson, view, reload }: { lesson: LessonView; view: StepsView; reload: () => void }) {
  const [version, setVersion] = useState(view.version)
  const [steps, setSteps] = useState<DraftStep[]>(() => view.steps.map((s) => ({ ...s, key: newId() })))
  const [urls, setUrls] = useState(view.audioUrls)
  const [openKey, setOpenKey] = useState<string | null>(null)
  const [type, setType] = useState<StepType>('SCENARIO')
  const [dirty, setDirty] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [saving, setSaving] = useState(false) // isPending tới trễ một nhịp, chữ gõ kịp lọt vào
  const [preview, setPreview] = useState<{ steps: DraftStep[]; n: number } | null>(null)
  const save = useCmsWrite((body: object) => api<StepsView>(path(lesson.id), { method: 'PUT', body: JSON.stringify(body) }))
  const conflict = save.error instanceof ApiError && save.error.status === 409
  useDirtyReport('steps', dirty) // popup bài giảng hỏi lại khi đóng

  const change = (next: DraftStep[]) => {
    setSteps(next)
    setDirty(true)
    setPreview(null)
  }
  const move = (i: number, by: number) => {
    const next = [...steps]
    ;[next[i], next[i + by]] = [next[i + by], next[i]]
    change(next)
  }
  const add = () => {
    const step = newStep(type)
    change([...steps, step])
    setOpenKey(step.key)
  }
  const submit = () => {
    setSaving(true)
    save.mutate({ version, steps: steps.map((s) => ({ id: s.id, type: s.type, content: s.content })) }, {
      onSuccess: (saved) => {
        setVersion(saved.version)
        // giữ key để ô đang mở không bị dựng lại
        setSteps((now) => saved.steps.map((s, i) => ({ ...s, key: now[i]?.key ?? newId() })))
        setUrls((u) => ({ ...u, ...saved.audioUrls }))
        setDirty(false)
      },
      onSettled: () => setSaving(false),
    })
  }

  return (
    <div className="flex flex-col gap-3">
      {/* z-[60]: hộp hỏi phải nằm trên popup bài giảng (z-50). */}
      <div className="relative z-[60] empty:hidden">
        <LeaveGuard active={dirty} title="Rời trang khi chưa lưu?" note="Các bước chưa lưu sẽ mất." />
      </div>
      {/* Khóa khi đang lưu hoặc tải âm thanh: kết quả về ghi đè bản nháp nên chữ gõ thêm sẽ mất. */}
      <UploadingContext.Provider value={setUploading}>
      <fieldset disabled={saving || uploading} className="contents">
      <ol className="flex flex-col gap-2">
        {steps.map((s, i) => {
          const name = `bước ${i + 1}`
          const open = openKey === s.key
          return (
            <li key={s.key} className="rounded-[8px] border border-line">
              <div className="flex flex-wrap items-center gap-2 p-2">
                <button type="button" aria-expanded={open} className="min-h-11 min-w-0 flex-1 text-left text-sm font-extrabold text-ink md:min-h-9" onClick={() => setOpenKey(open ? null : s.key)}>
                  {i + 1}. {stepLabel[s.type]}{s.content.title ? ` · ${s.content.title}` : ''}
                </button>
                {s.complete === false && <span className="rounded-full bg-muted px-2 py-0.5 text-xs font-extrabold text-danger-fg">Thiếu nội dung</span>}
                <button type="button" className={small} aria-label={`Đưa ${name} lên`} disabled={i === 0} onClick={() => move(i, -1)}>↑</button>
                <button type="button" className={small} aria-label={`Đưa ${name} xuống`} disabled={i === steps.length - 1} onClick={() => move(i, 1)}>↓</button>
                <button type="button" className={small} aria-label={`Nhân bản ${name}`} onClick={() => change([...steps.slice(0, i + 1), duplicateStep(s), ...steps.slice(i + 1)])}>Nhân bản</button>
                <button type="button" className={small} aria-label={`Xóa ${name}`} onClick={() => window.confirm(`Xóa ${name}?`) && change(steps.filter((x) => x.key !== s.key))}>Xóa</button>
              </div>
              {open && (
                <div className="border-t border-line p-2">
                  <StepEditor type={s.type} content={s.content} urls={urls} onUrl={(id, url) => setUrls((u) => ({ ...u, [id]: url }))}
                    onChange={(content) => change(steps.map((x) => (x.key === s.key ? { ...x, content, complete: undefined } : x)))} />
                </div>
              )}
            </li>
          )
        })}
      </ol>
      <div className="flex flex-wrap items-end gap-2">
        <label className="flex flex-col gap-1 text-xs font-bold text-ink-secondary">
          Loại bước
          <select className={input} value={type} onChange={(e) => setType(e.target.value as StepType)}>
            {STEP_TYPES.map((t) => <option key={t} value={t}>{stepLabel[t]}</option>)}
          </select>
        </label>
        <Button onClick={add}>Thêm bước</Button>
        <Button variant="primary" disabled={!dirty} onClick={submit}>Lưu các bước</Button>
        <Button disabled={!steps.length} onClick={() => setPreview((p) => ({ steps, n: (p?.n ?? 0) + 1 }))}>Xem trước</Button>
        {dirty && <span role="status" className="text-xs font-bold text-ink-secondary">Chưa lưu</span>}
      </div>
      </fieldset>
      </UploadingContext.Provider>
      {save.isError && <WriteError error={save.error} onRetry={() => save.reset()} />}
      {conflict && <Button className="self-start" onClick={reload}>Tải lại các bước</Button>}
      {preview && (
        <section aria-label="Xem trước" className="mx-auto flex w-full max-w-xl flex-col gap-2 rounded-[12px] border border-line bg-page p-3">
          <button type="button" className={`${small} self-end`} onClick={() => setPreview(null)}>Đóng xem trước</button>
          <LessonSteps key={preview.n} data={previewData(preview.steps, urls, lesson.learningObjective ?? null, lesson.estimatedMinutes ?? null)} gateway={previewGateway(preview.steps)} />
        </section>
      )}
    </div>
  )
}

// FR-LMS-05: soạn danh sách bước; lưu cả danh sách kèm version, người lưu sau nhận 409.
export function StepsCard({ lesson }: { lesson: LessonView }) {
  const [loaded, setLoaded] = useState(0)
  // Bản nháp nằm trong Editor: không tự tải lại đè lên chữ đang gõ.
  const q = useQuery({ queryKey: ['lesson-steps-admin', lesson.id], queryFn: () => api<StepsView>(path(lesson.id)), staleTime: Infinity, gcTime: 0, refetchOnWindowFocus: false })
  return (
    <Card title="Các bước">
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} />
        : <Editor key={loaded} lesson={lesson} view={q.data} reload={() => void q.refetch().then(() => setLoaded((n) => n + 1))} />}
    </Card>
  )
}
