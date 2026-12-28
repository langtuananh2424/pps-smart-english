import { zodResolver } from '@hookform/resolvers/zod'
import { useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { todayIso } from '../../../auth/consent'
import { optionalEmailSchema, usernameSchema } from '../../../auth/schemas'
import { Button } from '../../../components/staff'
import { WriteError } from '../../admin/ui'
import { Field } from '../ui'
import { downloadTemplate, MAX_FILE_BYTES, MAX_ROWS, previewFile, type StudentRow } from './api'

const TABS = [
  ['EXCEL', 'Tải file Excel'],
  ['FORM', 'Thêm từng học viên'],
] as const

interface Props {
  rows: StudentRow[]
  onReplace: (rows: StudentRow[]) => void
  onAdd: (row: Omit<StudentRow, 'row'>) => void
}

// Hai nguồn danh sách: file Excel (thay cả danh sách) hoặc form từng người (thêm vào cuối).
export function StudentsSource({ rows, onReplace, onAdd }: Props) {
  const [tab, setTab] = useState<'EXCEL' | 'FORM'>('EXCEL')
  return (
    <div className="flex flex-col gap-3">
      <div className="inline-flex self-start rounded-[8px] border border-line bg-surface p-0.5" role="group" aria-label="Cách thêm học viên">
        {TABS.map(([v, l]) => (
          <button
            key={v}
            type="button"
            aria-pressed={tab === v}
            onClick={() => setTab(v)}
            className={`min-h-11 rounded-[6px] px-3 text-[13px] font-bold focus-visible:outline-2 focus-visible:outline-brand md:min-h-8 ${tab === v ? 'bg-subtle text-brand-strong' : 'text-ink-secondary'}`}
          >
            {l}
          </button>
        ))}
      </div>
      {tab === 'EXCEL' ? <ExcelSource hasRows={rows.length > 0} onReplace={onReplace} /> : <OneStudentForm full={rows.length >= MAX_ROWS} onAdd={onAdd} />}
    </div>
  )
}

function ExcelSource({ hasRows, onReplace }: { hasRows: boolean; onReplace: (rows: StudentRow[]) => void }) {
  const input = useRef<HTMLInputElement>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<{ e: unknown; retry: () => void } | null>(null)
  const [message, setMessage] = useState('')
  const [warnings, setWarnings] = useState<string[]>([])

  const read = async (file: File) => {
    setError(null)
    setMessage('')
    setWarnings([])
    if (file.size > MAX_FILE_BYTES) return setMessage('File lớn hơn 2 MB. Hãy chia danh sách thành nhiều file.')
    setBusy(true)
    try {
      const r = await previewFile(file)
      onReplace(r.rows)
      setWarnings(r.warnings)
      setMessage(`Đã đọc ${r.rows.length} học viên từ file ${file.name}.`)
    } catch (e) {
      setError({ e, retry: () => read(file) })
    } finally {
      setBusy(false)
      if (input.current) input.current.value = '' // chọn lại cùng file vẫn đọc lại
    }
  }
  const template = async () => {
    setError(null)
    try {
      await downloadTemplate()
    } catch (e) {
      setError({ e, retry: template })
    }
  }

  return (
    <div className="flex flex-col gap-2">
      <p className="text-[13px] text-ink-secondary">
        Cột bắt buộc: Tên đăng nhập, Họ và tên. Có thể thêm Email, Ngày sinh (dd/mm/yyyy). Tối đa {MAX_ROWS} học viên, 2 MB.{hasRows && ' Chọn file mới sẽ thay danh sách hiện tại.'}
      </p>
      <div className="flex flex-wrap gap-2">
        <Button variant="primary" onClick={() => input.current?.click()} disabled={busy}>
          {busy ? 'Đang đọc file...' : 'Chọn file Excel'}
        </Button>
        <Button variant="ghost" onClick={template}>
          Tải file mẫu
        </Button>
        <input
          ref={input}
          type="file"
          accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          className="sr-only"
          aria-label="File Excel danh sách học viên"
          onChange={(e) => e.target.files?.[0] && read(e.target.files[0])}
        />
      </div>
      {message && (
        <p role="status" className="text-[13px] font-bold text-ink">
          {message}
        </p>
      )}
      {warnings.length > 0 && (
        <ul className="list-disc pl-5 text-[13px] text-reward-fg">
          {warnings.map((w) => (
            <li key={w}>{w}</li>
          ))}
        </ul>
      )}
      {error && <WriteError error={error.e} onRetry={error.retry} />}
    </div>
  )
}

const oneSchema = z.object({
  username: usernameSchema,
  email: optionalEmailSchema,
  fullName: z.string().trim().max(100, 'Họ và tên tối đa 100 ký tự'),
  dateOfBirth: z.string().refine((v) => !v || v <= todayIso(), 'Ngày sinh không thể ở tương lai'),
})
type One = z.output<typeof oneSchema>

function OneStudentForm({ full, onAdd }: { full: boolean; onAdd: (row: Omit<StudentRow, 'row'>) => void }) {
  const { register, handleSubmit, reset, setFocus, formState: { errors } } = useForm<z.input<typeof oneSchema>, unknown, One>({
    resolver: zodResolver(oneSchema),
    mode: 'onTouched',
    defaultValues: { username: '', email: '', fullName: '', dateOfBirth: '' },
  })
  const add = (v: One) => {
    onAdd({ username: v.username, email: v.email ?? '', fullName: v.fullName, dateOfBirth: v.dateOfBirth })
    reset()
    setFocus('username')
  }
  return (
    <form onSubmit={handleSubmit(add)} noValidate className="flex flex-col gap-3">
      <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
        <Field id="pv-username" label="Tên đăng nhập" placeholder="vd: an.nguyen" reg={register('username')} error={errors.username} />
        <Field id="pv-email" label="Email (không bắt buộc)" type="email" placeholder="vd: hocvien@truong.edu.vn" reg={register('email')} error={errors.email} />
        <Field id="pv-name" label="Họ và tên" placeholder="Bắt buộc với tài khoản mới" reg={register('fullName')} error={errors.fullName} />
        <Field id="pv-dob" label="Ngày sinh (không bắt buộc)" type="date" reg={register('dateOfBirth')} error={errors.dateOfBirth} />
      </div>
      <Button type="submit" variant="secondary" className="self-start" disabled={full}>
        {full ? `Đã đủ ${MAX_ROWS} học viên` : 'Thêm vào danh sách'}
      </Button>
    </form>
  )
}
