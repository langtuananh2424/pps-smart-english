import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button, Card, Field, Label, PageHeader } from '../../components/staff'
import { api, ApiError } from '../../lib/api'
import { LeaveGuard } from '../practice/LeaveGuard'
import { Loading, RetryError } from './ui'

type Weights = Record<string, number>
const KEY = ['admin', 'ai-weights']
const MAX = 20 // khớp AiTaskWeights.MAX_WEIGHT

// Tên dễ hiểu cho mã tác vụ (AiTask); mã mới chưa có tên thì hiện nguyên mã để không giấu dòng nào.
const LABELS: Record<string, { name: string; hint: string }> = {
  WRITING_TASK1: { name: 'Writing Task 1', hint: 'Mỗi bài viết được chấm' },
  WRITING_TASK2: { name: 'Writing Task 2', hint: 'Mỗi bài viết được chấm' },
  SPEAKING_PART: { name: 'Speaking', hint: 'Mỗi phần nói được chấm' },
  REWRITE_SET: { name: 'Viết lại câu', hint: 'Mỗi bộ, trừ một lần khi nộp' },
  REFLEX_SET: { name: 'Phản xạ nói', hint: 'Mỗi bộ, trừ một lần khi nộp' },
  REFLEX_CLIP_WRITE: { name: 'Clip phản xạ · bước viết', hint: 'Mỗi vòng viết được chấm' },
  REFLEX_CLIP_SPEAK: { name: 'Clip phản xạ · bước nói', hint: 'Mỗi clip, trừ một lần khi nộp' },
}
const ORDER = Object.keys(LABELS)
const sortCodes = (codes: string[]) => [...codes].sort((a, b) => (ORDER.indexOf(a) + 1 || 99) - (ORDER.indexOf(b) + 1 || 99) || a.localeCompare(b))

const useWeights = () => useQuery({ queryKey: KEY, queryFn: () => api<{ weights: Weights }>('/admin/ai-weights').then((r) => r.weights) })

// D-32, FR-AI-04: số lượt chấm AI trừ cho mỗi loại tác vụ (product.manage). Đổi chỉ áp dụng cho lần chấm sau.
export function AiWeightsPage() {
  const q = useWeights()
  return (
    <>
      <PageHeader
        title="Trọng số lượt AI"
        subtitle="Mỗi lần chấm AI trừ bao nhiêu lượt của học viên. Đổi số chỉ áp dụng cho lần chấm sau, không trừ lại bài đã chấm."
      />
      {q.isPending ? (
        <Loading text="Đang tải trọng số…" />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải trọng số lượt AI" />
      ) : (
        <WeightsForm initial={q.data} />
      )}
    </>
  )
}

function WeightsForm({ initial }: { initial: Weights }) {
  const qc = useQueryClient()
  const [values, setValues] = useState<Record<string, string>>(() => Object.fromEntries(Object.entries(initial).map(([k, v]) => [k, String(v)])))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const save = useMutation({
    mutationFn: (weights: Weights) => api<{ weights: Weights }>('/admin/ai-weights', { method: 'PUT', body: JSON.stringify({ weights }) }).then((r) => r.weights),
    onSuccess: (w) => qc.setQueryData(KEY, w),
  })
  const codes = sortCodes(Object.keys(initial))
  const dirty = codes.some((c) => values[c] !== String(initial[c]))

  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    setMsg('')
    setSaved(false)
    const errs: Record<string, string> = {}
    const changed: Weights = {}
    for (const c of codes) {
      const n = Number(values[c])
      if (!/^\d+$/.test(values[c].trim()) || n < 1 || n > MAX) errs[c] = `Nhập số nguyên từ 1 đến ${MAX}`
      else if (n !== initial[c]) changed[c] = n
    }
    setErrors(errs)
    if (Object.keys(errs).length || !Object.keys(changed).length) return
    save.mutate(changed, {
      onSuccess: () => setSaved(true),
      onError: (err) => {
        // Máy chủ trả lỗi theo ô dạng details["weights.MÃ"]
        const details = err instanceof ApiError && err.details && typeof err.details === 'object' ? (err.details as Record<string, string>) : {}
        const key = Object.keys(details).find((k) => codes.includes(k.replace(/^weights\./, '')))
        if (key) setErrors({ [key.replace(/^weights\./, '')]: details[key] })
        else setMsg(err instanceof Error ? err.message : 'Không lưu được, thử lại sau.')
      },
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex max-w-2xl flex-col gap-4">
      <LeaveGuard active={dirty && !save.isPending} title="Rời trang khi chưa lưu?" note="Trọng số đã sửa sẽ mất." />
      <Card title="Lượt trừ cho mỗi lần chấm">
        <ul className="flex flex-col divide-y divide-line">
          {codes.map((c) => {
            const label = LABELS[c]
            const id = `w-${c}`
            return (
              <li key={c} className="flex flex-wrap items-start justify-between gap-3 py-3 first:pt-0 last:pb-0">
                <div className="min-w-0">
                  <Label htmlFor={id}>{label?.name ?? c}</Label>
                  <p id={`${id}-hint`} className="text-xs text-ink-secondary">{label?.hint ?? 'Tác vụ chưa có tên hiển thị'}</p>
                </div>
                <div className="w-28">
                  <Field
                    id={id}
                    type="number"
                    inputMode="numeric"
                    min={1}
                    max={MAX}
                    value={values[c]}
                    aria-invalid={!!errors[c]}
                    aria-describedby={[errors[c] ? `${id}-err` : '', `${id}-hint`].filter(Boolean).join(' ')}
                    onChange={(e) => {
                      setSaved(false)
                      setValues((v) => ({ ...v, [c]: e.target.value }))
                    }}
                  />
                  {errors[c] && <p id={`${id}-err`} role="alert" className="mt-1 text-xs font-bold text-danger-fg">{errors[c]}</p>}
                </div>
              </li>
            )
          })}
        </ul>
      </Card>
      {msg && <p role="alert" className="text-sm font-bold text-danger-fg">{msg}</p>}
      {saved && <p role="status" className="text-sm font-bold text-success-fg">Đã lưu. Lần chấm tiếp theo trừ lượt theo số mới.</p>}
      <div>
        <Button type="submit" variant="primary" disabled={!dirty || save.isPending}>
          {save.isPending ? 'Đang lưu…' : 'Lưu trọng số'}
        </Button>
      </div>
    </form>
  )
}
