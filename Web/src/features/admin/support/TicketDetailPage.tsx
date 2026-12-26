import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useRef } from 'react'
import { useForm } from 'react-hook-form'
import { useParams } from 'react-router'
import { z } from 'zod'
import { Button, ButtonLink, Card, KeyValue, PageHeader, Status, Textarea } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { useMyPermissions } from '../api'
import { useStudent } from '../studentsApi'
import { fmtTime, Loading, RetryError, staffLabel, WriteError } from '../ui'
import { useTicketActions, useTicketThread, type TicketMessage } from './api'
import { STATUS } from './TicketInboxPage'

const schema = z.object({ body: z.string().trim().min(1, 'Vui lòng nhập nội dung').max(2000, 'Tối đa 2000 ký tự') })

function Bubble({ m }: { m: TicketMessage }) {
  return (
    <li className={`flex max-w-[85%] flex-col gap-1 rounded-[12px] p-3 ${m.fromStaff ? 'self-end bg-subtle' : 'self-start bg-muted'}`}>
      <span className="text-xs font-semibold text-ink-secondary">{m.fromStaff ? 'Nhân viên' : 'Học viên'} · {fmtTime(m.createdAt)}</span>
      <p className="whitespace-pre-wrap break-words text-[13px] text-ink">{m.body}</p>
    </li>
  )
}

// Thẻ thông tin học viên (Figma 482:14788): cần student.view mới tải được hồ sơ.
function StudentCard({ id, email, name }: { id: number; email: string; name: string | null }) {
  const canView = useMyPermissions().data?.has('student.view') ?? false
  const s = useStudent(String(id), canView).data
  const items = [{ label: 'Học viên', value: name ?? email }, { label: 'Email', value: email }]
  if (canView) {
    items.push(
      { label: 'Khóa đang học', value: s ? s.enrollments.filter((e) => e.status === 'ACTIVE').map((e) => e.courseTitle).join(', ') || 'Chưa có' : '…' },
      { label: 'Đơn gần nhất', value: s ? (s.orders[0]?.code ?? 'Chưa có') : '…' },
      { label: 'Lượt mua thêm còn lại', value: s ? String(s.quota.pool) : '…' },
    )
  }
  return (
    <Card title="Thông tin học viên">
      <KeyValue columns={1} items={items} />
      {canView && (
        <ButtonLink to={`/quan-tri/hoc-vien/${id}`} variant="ghost" className="mt-3 -ml-3.5">
          Xem hồ sơ
        </ButtonLink>
      )}
    </Card>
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

  if (q.isPending) return <Loading text="Đang tải ticket…" />
  if (!t && q.error instanceof ApiError && q.error.status === 404) return <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy ticket.</p>
  if (!t) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải ticket" />

  return (
    <>
      <PageHeader
        breadcrumb={[{ label: 'Hộp thư ticket', to: '/quan-tri/ticket' }, { label: `#${t.id}` }]}
        title={`#${t.id} · ${t.subject}`}
        status={<Status tone={STATUS[t.status].tone}>{STATUS[t.status].label}</Status>}
        actions={
          <>
            {t.status === 'CLOSED' ? null : (
              <Button onClick={() => act.close.mutate()} disabled={act.close.isPending}>
                Đóng ticket
              </Button>
            )}
            {t.status === 'OPEN' && (
              <Button variant="primary" onClick={() => act.claim.mutate()} disabled={act.claim.isPending}>
                Nhận xử lý
              </Button>
            )}
          </>
        }
      />
      {error && <WriteError error={error} />}
      <div className="flex flex-col gap-4 lg:flex-row lg:items-start">
        <Card title="Trò chuyện" className="min-w-0 flex-1">
          <ul aria-label="Tin nhắn" aria-live="polite" className="flex max-h-[480px] flex-col gap-2 overflow-y-auto">
            {q.data?.messages.map((m) => (
              <Bubble key={m.id} m={m} />
            ))}
            <li ref={end} aria-hidden="true" />
          </ul>
          {t.status === 'CLOSED' ? (
            <p className="mt-4 text-[13px] text-ink-secondary">Ticket đã đóng.</p>
          ) : (
            <form onSubmit={send} noValidate className="mt-4 flex flex-col gap-1.5 border-t border-line pt-4">
              <label htmlFor="reply" className={staffLabel}>
                Soạn tin nhắn
              </label>
              <Textarea id="reply" rows={3} aria-invalid={!!form.formState.errors.body} {...form.register('body')} />
              {form.formState.errors.body && (
                <p role="alert" className="text-xs font-bold text-danger-fg">
                  {form.formState.errors.body.message}
                </p>
              )}
              <Button type="submit" variant="primary" disabled={act.reply.isPending} className="self-end">
                {act.reply.isPending ? 'Đang gửi…' : 'Gửi'}
              </Button>
            </form>
          )}
        </Card>
        <div className="lg:w-[360px] lg:shrink-0">
          <StudentCard id={t.studentId} email={t.studentEmail} name={t.studentName} />
        </div>
      </div>
    </>
  )
}
