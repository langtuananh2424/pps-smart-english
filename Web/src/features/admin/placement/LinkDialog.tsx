import { useState, type FormEvent } from 'react'
import { Button, ButtonLink, Field, Label, Select, Textarea } from '../../../components/staff'
import { AdminDialog, confirmDiscard, FieldError } from '../AdminDialog'
import { usePlacementBanks } from '../cms/exams/api'
import { detailsOf } from '../cms/questions/util'
import { Loading, RetryError, WriteError } from '../ui'
import { placementWrites, usePlacementWrite } from './api'
import { fromVn, vnClock, vnDate } from './vnTime'

const MAX_USES = 1000
const DEFAULT_DAYS = 30

// FR-ADM-06 (D-262): tạo link; mã chỉ trả về một lần nên hiện ngay để chép.
export function LinkDialog({ onClose }: { onClose: () => void }) {
  const banks = usePlacementBanks()
  const write = usePlacementWrite<{ id: number; url: string }>()
  const [initial] = useState(() => {
    const d = new Date(Date.now() + DEFAULT_DAYS * 86_400_000)
    return { testId: '', maxUses: '1', date: vnDate(d), time: vnClock(d), note: '' }
  })
  const [v, setV] = useState(initial)
  const [local, setLocal] = useState<Record<string, string>>({})
  const [copy, setCopy] = useState<'' | 'done' | 'failed'>('')
  const set = (k: keyof typeof initial) => (e: { target: { value: string } }) => setV((x) => ({ ...x, [k]: e.target.value }))
  const errors: Record<string, unknown> = { ...detailsOf(write.error), ...local }
  const err = (k: string) => errors[k] as string | undefined
  const close = () => confirmDiscard(JSON.stringify(v) !== JSON.stringify(initial)) && onClose()

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const uses = Number(v.maxUses)
    const expires = fromVn(v.date, v.time)
    const bad: Record<string, string> = {}
    if (!v.testId) bad.testId = 'Chọn đề'
    if (!/^\d+$/.test(v.maxUses.trim()) || uses > MAX_USES) bad.maxUses = `Số lượt từ 0 đến ${MAX_USES}`
    if (!(expires.getTime() > Date.now())) bad.expiresAt = 'Hạn phải ở tương lai'
    setLocal(bad)
    if (Object.keys(bad).length) return
    write.mutate(() => placementWrites.createLink({ testId: Number(v.testId), maxUses: uses, expiresAt: expires.toISOString(), note: v.note.trim() || undefined }))
  }

  const created = write.data
  if (created) {
    const copyUrl = () =>
      navigator.clipboard.writeText(created.url).then(
        () => setCopy('done'),
        () => {
          ;(document.getElementById('pl-url') as HTMLInputElement | null)?.select()
          setCopy('failed')
        },
      )
    return (
      <AdminDialog title="Đã tạo link" onClose={() => confirmDiscard(copy !== 'done', 'Link chỉ hiện một lần. Đóng mà chưa chép?') && onClose()}>
        <p className="rounded-[8px] bg-reward-bg p-3 text-[13px] font-semibold text-ink">Link chỉ hiện một lần. Hãy chép trước khi đóng.</p>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="pl-url">Link làm bài</Label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <Field id="pl-url" readOnly value={created.url} onFocus={(e) => e.currentTarget.select()} className="min-w-0 flex-1" />
            <Button variant="primary" onClick={copyUrl}>
              Chép link
            </Button>
          </div>
          <p role="status" className={`text-xs font-bold ${copy === 'failed' ? 'text-danger-fg' : 'text-success-fg'}`}>
            {copy === 'done' ? 'Đã chép.' : copy === 'failed' ? 'Không chép được. Nhấn Ctrl+C.' : ''}
          </p>
        </div>
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <ButtonLink to={`/quan-tri/dau-vao/link/${created.id}`} onClick={onClose}>
            Chi tiết
          </ButtonLink>
          <Button onClick={onClose}>Đóng</Button>
        </div>
      </AdminDialog>
    )
  }

  const tests = banks.data?.filter((b) => b.status === 'PUBLISHED') ?? []
  const busy = write.isPending
  const aria = (k: string, id: string, hint?: string) => ({ 'aria-invalid': !!err(k), 'aria-describedby': err(k) ? `${id}-err` : hint })
  return (
    <AdminDialog title="Tạo link" onClose={close} busy={busy}>
      {banks.isPending ? (
        <Loading text="Đang tải đề…" />
      ) : banks.isError ? (
        <RetryError error={banks.error} onRetry={() => banks.refetch()} title="Không thể tải đề" />
      ) : tests.length === 0 ? (
        <p className="font-semibold text-ink-secondary">Chưa có đề đầu vào đang xuất bản.</p>
      ) : (
        <form noValidate onSubmit={submit} className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="pl-test">Đề</Label>
            <Select id="pl-test" value={v.testId} onChange={set('testId')} {...aria('testId', 'pl-test')}>
              <option value="">Chọn đề</option>
              {tests.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.title}
                </option>
              ))}
            </Select>
            <FieldError id="pl-test-err" message={err('testId')} />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="pl-uses">Số lượt</Label>
            <Field id="pl-uses" inputMode="numeric" value={v.maxUses} onChange={set('maxUses')} {...aria('maxUses', 'pl-uses', 'pl-uses-hint')} />
            <p id="pl-uses-hint" className="text-xs text-ink-secondary">
              0 là không giới hạn.
            </p>
            <FieldError id="pl-uses-err" message={err('maxUses')} />
          </div>
          <fieldset className="flex flex-col gap-1.5">
            <legend className="mb-1.5 text-[13px] font-bold text-ink">Hết hạn (giờ Việt Nam)</legend>
            <div className="grid grid-cols-2 gap-2">
              <Field type="date" aria-label="Ngày hết hạn" value={v.date} onChange={set('date')} {...aria('expiresAt', 'pl-exp')} />
              <Field type="time" aria-label="Giờ hết hạn" value={v.time} onChange={set('time')} {...aria('expiresAt', 'pl-exp')} />
            </div>
            <FieldError id="pl-exp-err" message={err('expiresAt')} />
          </fieldset>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="pl-note">Ghi chú</Label>
            <Textarea id="pl-note" rows={2} maxLength={500} value={v.note} onChange={set('note')} {...aria('note', 'pl-note')} />
            <FieldError id="pl-note-err" message={err('note')} />
          </div>
          {write.error != null && <WriteError error={write.error} hideDetails />}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button onClick={close} disabled={busy}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" disabled={busy}>
              Tạo link
            </Button>
          </div>
        </form>
      )}
    </AdminDialog>
  )
}
