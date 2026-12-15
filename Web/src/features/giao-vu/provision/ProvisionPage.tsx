import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, type Path } from 'react-hook-form'
import { Button, Card, PageHeader } from '../../../components/staff'
import { EmptyState } from '../../../components/states'
import { ApiError } from '../../../lib/api'
import { useCursorList, useMyPermissions } from '../../admin/api'
import { Loading, RetryError, WriteError } from '../../admin/ui'
import { Modal } from '../../practice/Modal'
import type { ClassRow } from '../api'
import { MAX_ROWS, useCheck, useConfirm, useProvisionCourses, type BatchSettings, type CheckResult, type StudentRow } from './api'
import { ProvisionResult } from './ProvisionResult'
import { ResetTempPasswordCard } from './ResetTempPasswordCard'
import { fmtIso, RowsTable } from './RowsTable'
import { defaultSettings, settingsSchema, SettingsFields, type Settings } from './SettingsFields'
import { StudentsSource } from './StudentsSource'

type Body = BatchSettings & { rows: StudentRow[] }
const toBody = (v: Settings, rows: StudentRow[]): Body => ({
  courseId: Number(v.courseId),
  accessUntil: v.accessUntil,
  classId: v.classId ? Number(v.classId) : null,
  delivery: v.delivery,
  mode: v.mode,
  reissuePending: v.reissuePending,
  rows,
})
// Kết quả kiểm từng dòng không phụ thuộc chế độ ghi nên đổi chế độ không bắt kiểm lại.
const keyOf = (b: Body) => JSON.stringify({ ...b, mode: undefined })
const SETTING_FIELDS: readonly string[] = ['courseId', 'accessUntil', 'classId']
const settingErrors = (e: unknown): [Path<Settings>, string][] =>
  e instanceof ApiError && e.details && typeof e.details === 'object'
    ? Object.entries(e.details as Record<string, unknown>).flatMap(([k, m]) => (SETTING_FIELDS.includes(k) && typeof m === 'string' ? [[k as Path<Settings>, m] as [Path<Settings>, string]] : []))
    : []

// FR-CLS-08, D-206: giáo vụ tạo tài khoản học viên trường liên kết, cấp khóa có hạn và xếp lớp; kiểm trước, ghi sau.
export function ProvisionPage() {
  const courses = useProvisionCourses()
  const perms = useMyPermissions()
  const canPlace = !!perms.data?.has('class.manage')
  const form = useForm<Settings>({ resolver: zodResolver(settingsSchema), mode: 'onTouched', defaultValues: defaultSettings })
  const [rows, setRows] = useState<StudentRow[]>([])
  const [rowsError, setRowsError] = useState('')
  const [checked, setChecked] = useState<{ key: string; result: CheckResult; changed?: boolean } | null>(null)
  const [asking, setAsking] = useState(false)
  const [done, setDone] = useState<CheckResult | null>(null)
  const check = useCheck()
  const confirm = useConfirm()

  const values = form.watch()
  const key = keyOf(toBody(values, rows))
  const current = checked?.key === key ? checked : null // đổi thông số hay danh sách thì phải kiểm lại
  const course = courses.data?.find((c) => String(c.id) === values.courseId)
  // Cùng khóa cache với ô chọn lớp (useOpenClasses); chỉ gọi khi đã chọn lớp.
  const openClasses = useCursorList<ClassRow>('gv-open', '/admin/classes', { status: 'OPEN', courseId: values.courseId }, 100, !!values.classId)
  const cls = openClasses.data?.pages.flatMap((p) => p.data).find((c) => String(c.id) === values.classId)

  const setRowsAnd = (next: StudentRow[]) => {
    setRows(next)
    setRowsError('')
  }
  const addRow = (r: Omit<StudentRow, 'row'>) => setRowsAnd([...rows, { ...r, row: rows.reduce((m, x) => Math.max(m, x.row), 0) + 1 }])

  // Lỗi theo trường của máy chủ (khóa ngừng bán, lớp đã đóng...) gắn vào ô; còn lại hiện chung.
  const fieldErrors = (e: unknown) => {
    const hits = settingErrors(e)
    hits.forEach(([k, msg]) => form.setError(k, { message: msg }))
    return hits.length > 0
  }

  // Báo cùng lúc lỗi thông số và danh sách trống.
  const runCheck = () => {
    if (rows.length === 0) setRowsError('Thêm ít nhất một học viên')
    return form.handleSubmit((v) => {
      if (rows.length === 0) return
      const body = toBody(v, rows)
      check.mutate(body, { onSuccess: (result) => setChecked({ key: keyOf(body), result }), onError: fieldErrors })
    })()
  }

  const submit = () => {
    const body = toBody(values, rows)
    confirm.mutate(body, {
      onSuccess: (result) => {
        setAsking(false)
        if (result.written) setDone(result)
        else setChecked({ key: keyOf(body), result, changed: true }) // dữ liệu đổi sau lần kiểm: chưa ghi gì
      },
      onError: (e) => fieldErrors(e) && setAsking(false),
    })
  }

  const reset = () => {
    setDone(null)
    setChecked(null)
    setRows([])
    form.reset(defaultSettings)
    check.reset()
    confirm.reset()
  }

  const header = <PageHeader title="Nhập học viên" subtitle="Tạo tài khoản, cấp khóa và xếp lớp cho học viên trường liên kết" />
  if (courses.isPending) return <>{header}<Loading /></>
  if (courses.isError) return <>{header}<RetryError error={courses.error} onRetry={() => courses.refetch()} /></>
  if (courses.data.length === 0)
    return (
      <>
        {header}
        <EmptyState title="Chưa có khóa học đang bán" hint="Cần ít nhất một khóa đã xuất bản để cấp cho học viên. Quản trị nội dung xuất bản khóa ở khu CMS." />
      </>
    )
  if (done) return <>{header}<ProvisionResult result={done} courseTitle={course?.title ?? ''} className={cls?.name ?? null} onNext={reset} /></>

  const r = current?.result
  const results = r ? new Map(r.rows.map((x) => [x.row, x])) : undefined
  const writable = r ? r.rows.filter((x) => x.status === 'NEW' || x.status === 'EXISTING').length : 0
  const blocked = !r || !!r.batchError || writable === 0 || (values.mode === 'ALL_OR_NOTHING' && r.summary.errors > 0)

  return (
    <>
      {header}
      <SettingsFields form={form} courses={courses.data} canPlace={canPlace} />
      <Card title={`2. Danh sách học viên (${rows.length}/${MAX_ROWS})`}>
        <div className="flex flex-col gap-4">
          <StudentsSource rows={rows} onReplace={setRowsAnd} onAdd={addRow} />
          {rowsError && (
            <p role="alert" className="text-[13px] font-bold text-danger-fg">
              {rowsError}
            </p>
          )}
          <RowsTable
            rows={rows}
            results={results}
            onRemove={(n) => setRowsAnd(rows.filter((x) => x.row !== n))}
            empty={<p className="text-[13px] text-ink-secondary">Chưa có học viên. Chọn file Excel hoặc thêm từng người.</p>}
          />
          {rows.length > 0 && (
            <Button variant="ghost" className="self-start" onClick={() => setRowsAnd([])}>
              Xóa cả danh sách
            </Button>
          )}
        </div>
      </Card>
      <Card title="3. Kiểm tra và tạo tài khoản">
        <div className="flex flex-col gap-3">
          {!r && <p className="text-[13px] text-ink-secondary">Kiểm tra để xem từng học viên sẽ được tạo mới, gia hạn hay báo lỗi. Bước này chưa ghi gì.</p>}
          {current?.changed && (
            <p role="alert" className="text-[13px] font-bold text-danger-fg">
              Dữ liệu đã thay đổi từ lần kiểm trước nên chưa ghi gì. Xem lại kết quả bên trên rồi thử lại.
            </p>
          )}
          {r && <CheckSummary result={r} />}
          {check.isError && <WriteError error={check.error} hideDetails={settingErrors(check.error).length > 0} />}
          <div className="flex flex-wrap gap-2">
            <Button variant={r ? 'secondary' : 'primary'} onClick={runCheck} disabled={check.isPending}>
              {check.isPending ? 'Đang kiểm tra...' : r ? 'Kiểm tra lại' : 'Kiểm tra danh sách'}
            </Button>
            {r && (
              <Button variant="primary" onClick={() => setAsking(true)} disabled={blocked}>
                Tạo tài khoản và cấp khóa
              </Button>
            )}
          </div>
          {r && !r.batchError && values.mode === 'ALL_OR_NOTHING' && r.summary.errors > 0 && (
            <p className="text-[13px] text-ink-secondary">Sửa hoặc bỏ các dòng lỗi, hoặc chọn &quot;Bỏ qua dòng lỗi&quot; ở bước 1 để ghi phần hợp lệ.</p>
          )}
        </div>
      </Card>
      {asking && r && (
        <Modal title="Tạo tài khoản và cấp khóa?" locked={confirm.isPending} onClose={() => setAsking(false)}>
          <ul className="mt-2 list-disc pl-5 text-[13px] text-ink">
            <li>
              {r.summary.created} tài khoản mới, {r.summary.reused} học viên đã có tài khoản
            </li>
            <li>
              Khóa {course?.title}, học đến hết {fmtIso(values.accessUntil)}
            </li>
            {cls && <li>Xếp {r.summary.placed} học viên vào lớp {cls.name}</li>}
            {r.summary.credentials > 0 && (
              <li>{values.delivery === 'INVITE' ? `Gửi email mời tới ${r.summary.credentials} học viên` : `Cấp mật khẩu tạm cho ${r.summary.credentials} học viên`}</li>
            )}
            {r.summary.errors > 0 && <li>Bỏ qua {r.summary.errors} dòng lỗi</li>}
          </ul>
          <p className="mt-3 text-[13px] text-ink-secondary">Tài khoản đã tạo không xóa hàng loạt được. Thao tác sẽ được ghi vào nhật ký.</p>
          {confirm.isError && (
            <div className="mt-3">
              <WriteError error={confirm.error} />
            </div>
          )}
          <div className="mt-5 flex flex-wrap justify-end gap-2">
            <Button onClick={() => setAsking(false)} disabled={confirm.isPending} data-autofocus>
              Hủy
            </Button>
            <Button variant="primary" onClick={submit} disabled={confirm.isPending}>
              {confirm.isPending ? 'Đang tạo...' : 'Xác nhận tạo'}
            </Button>
          </div>
        </Modal>
      )}
      <ResetTempPasswordCard />
    </>
  )
}

function CheckSummary({ result }: { result: CheckResult }) {
  const s = result.summary
  return (
    <div className="flex flex-col gap-2">
      {result.batchError && (
        <p role="alert" className="rounded-[8px] bg-danger-bg p-3 text-[13px] font-bold text-danger-fg">
          {result.batchError}
        </p>
      )}
      <p role="status" className="text-[13px] text-ink">
        <span className="font-bold">{s.total} dòng:</span> {s.created} tạo mới, {s.reused} đã có tài khoản, {s.unchanged} không thay đổi,{' '}
        <span className={s.errors ? 'font-bold text-danger-fg' : ''}>{s.errors} lỗi</span>
        {s.placed > 0 && `, ${s.placed} xếp lớp`}.
      </p>
    </div>
  )
}
