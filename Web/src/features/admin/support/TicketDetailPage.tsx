import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useRef } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useParams } from 'react-router'
import { z } from 'zod'
import { Pill } from '../../checkout/ui'
import { ApiError } from '../../../lib/api'
import { useMyPermissions } from '../api'
import { useStudent } from '../studentsApi'
import { fmtTime } from '../OrdersPage'
import { btnOutline, btnPrimary, inputCls, labelCls, Loading, PageHead, RetryError, Section, WriteError } from '../ui'
import { useTicketActions, useTicketThread, type TicketMessage } from './api'
import { STATUS } from './TicketInboxPage'

const schema = z.object({ body: z.string().trim().min(1, 'Vui lòng nhập nội dung').max(2000, 'Tối đa 2000 ký tự') })

function Bubble({ m }: { m: TicketMessage }) {
  return (
    <li className={`flex max-w-[85%] flex-col gap-1 rounded-md p-3 ${m.fromStaff ? 'self-end bg-brand-soft' : 'self-start bg-muted'}`}>
      <span className="text-[13px] font-extrabold text-ink-secondary">{m.fromStaff ? 'Nhân viên' : 'Học viên'} · {fmtTime(m.createdAt)}</span>
      <p className="whitespace-pre-wrap break-words font-semibold text-ink">{m.body}</p>
    </li>
  )
}

// Thẻ thông tin học viên (Figma 482:14788): cần student.view mới tải được hồ sơ.
function StudentCard({ id, email, name }: { id: number; email: string; name: string | null }) {
  const canView = useMyPermissions().data?.has('student.view') ?? false
  const s = useStudent(String(id), canView).data
  return (
    <Section title="Thông tin học viên">
      <p className="font-extrabold text-ink">{name ?? email}</p>
      <p className="break-words font-semibold text-ink-secondary">{email}</p>
      {canView && (
        <>
          <p className="font-semibold text-ink-secondary">Khóa đang học: {s ? s.enrollments.filter((e) => e.status === 'ACTIVE').map((e) => e.courseTitle).join(', ') || 'Chưa có' : '…'}</p>
          <p className="font-semibold text-ink-secondary">Đơn gần nhất: {s ? (s.orders[0]?.code ?? 'Chưa có') : '…'}</p>
          <p className="font-semibold text-ink-secondary">Lượt chấm mua thêm còn lại: {s ? s.quota.pool : '…'}</p>
          <Link to={`/quan-tri/hoc-vien/${id}`} className="inline-flex min-h-11 items-center font-extrabold text-brand-strong underline">
            Xem hồ sơ
          </Link>
        </>
      )}
    </Section>
  )
}

// FR-SUP-02, D-128: xem và trả lời ticket; nhận xử lý, đóng. Tin mới về qua polling (useTicketThread).
export function TicketDetailPage() {
  const { id = '' } = useParams()
  const q = useTicketThread(id)
  const act = useTicketActions(id)
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { body: '' } })
  const end = useRef<HTMLLIElement>(null)
  const count = q.data?.messages.length ?? 0
  // Thân hàm có ngoặc: scrollIntoView trả Promise trên Chrome, không được trả ra làm hàm dọn dẹp.
  useEffect(() => {
    end.current?.scrollIntoView?.({ block: 'end' })
  }, [count])

  const t = q.data?.ticket
  const send = form.handleSubmit(async ({ body }) => {
    await act.reply.mutateAsync(body).then(() => form.reset(), () => {})
  })
  const error = act.claim.error ?? act.reply.error ?? act.close.error

  return (
    <>
      <Link to="/quan-tri/ticket" className="inline-flex min-h-11 items-center self-start font-extrabold text-brand-strong underline">
        Hộp thư ticket
      </Link>
      {q.isPending ? (
        <Loading text="Đang tải ticket…" />
      ) : !t && q.error instanceof ApiError && q.error.status === 404 ? (
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy ticket.</p>
      ) : !t ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải ticket" />
      ) : (
        <>
          <PageHead kicker="Nhân viên hỗ trợ" title={`#${t.id} · ${t.subject}`} />
          <div className="flex flex-wrap items-center gap-3">
            <Pill className={STATUS[t.status].cls}>{STATUS[t.status].label}</Pill>
            {t.status === 'OPEN' && (
              <button type="button" onClick={() => act.claim.mutate()} disabled={act.claim.isPending} className={btnPrimary}>
                Nhận xử lý
              </button>
            )}
            {t.status !== 'CLOSED' && (
              <button type="button" onClick={() => act.close.mutate()} disabled={act.close.isPending} className={btnOutline}>
                Đóng ticket
              </button>
            )}
          </div>
          {error && <WriteError error={error} />}
          <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
            <Section title="Trò chuyện">
              <ul aria-label="Tin nhắn" aria-live="polite" className="flex max-h-[480px] flex-col gap-2 overflow-y-auto">
                {q.data?.messages.map((m) => (
                  <Bubble key={m.id} m={m} />
                ))}
                <li ref={end} aria-hidden="true" />
              </ul>
              {t.status === 'CLOSED' ? (
                <p className="font-semibold text-ink-secondary">Ticket đã đóng.</p>
              ) : (
                <form onSubmit={send} noValidate className="flex flex-col gap-2">
                  <label htmlFor="reply" className={labelCls}>
                    Soạn tin nhắn
                  </label>
                  <textarea id="reply" rows={3} aria-invalid={!!form.formState.errors.body} className={`${inputCls} py-3`} {...form.register('body')} />
                  {form.formState.errors.body && (
                    <p role="alert" className="text-sm font-bold text-danger-fg">
                      {form.formState.errors.body.message}
                    </p>
                  )}
                  <button type="submit" disabled={act.reply.isPending} className={`${btnPrimary} self-start`}>
                    {act.reply.isPending ? 'Đang gửi…' : 'Gửi phản hồi'}
                  </button>
                </form>
              )}
            </Section>
            <StudentCard id={t.studentId} email={t.studentEmail} name={t.studentName} />
          </div>
        </>
      )}
    </>
  )
}
