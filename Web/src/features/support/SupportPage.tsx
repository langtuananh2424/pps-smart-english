import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import { z } from 'zod'
import { FieldError } from '../../auth/AuthShell'
import { applyApiError } from '../../auth/formErrors'
import { ApiError } from '../../lib/api'
import { BlockError, Skeleton } from '../home/BlockState'
import { field, fieldLabel } from '../practice/questions/ui'
import { createTicket, useMyTickets, useSupportInfo } from './api'
import { card, Header, InfoCard, pillNeutral, pillPrimary } from './ui'

const schema = z.object({
  subject: z.string().trim().min(1, 'Vui lòng nhập tiêu đề').max(200, 'Tối đa 200 ký tự'),
  message: z.string().trim().min(1, 'Vui lòng nhập nội dung').max(2000, 'Tối đa 2000 ký tự'),
})
type Values = z.infer<typeof schema>

function NewTicketForm() {
  const navigate = useNavigate()
  const [serverError, setServerError] = useState('')
  const [activeId, setActiveId] = useState<number | null>(null)
  const create = useMutation({ mutationFn: createTicket })
  const { register, handleSubmit, setError, formState: { errors } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { subject: '', message: '' } })

  const onSubmit = async (v: Values) => {
    setServerError('')
    setActiveId(null)
    try {
      const r = await create.mutateAsync(v)
      navigate(`/ho-so/ticket/${r.ticket.id}`)
    } catch (e) {
      // Mỗi học viên một ticket chưa đóng: backend trả 409 kèm id ticket đang mở.
      if (e instanceof ApiError && e.code === 'ticket_active') setActiveId((e.details as { ticketId?: number } | undefined)?.ticketId ?? 0)
      else setServerError(applyApiError(e, setError, ['subject', 'message']))
    }
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className={card}>
      <h2 className="text-lg font-black text-ink">Gặp nhân viên hỗ trợ</h2>
      <div className="flex flex-col gap-1.5">
        <label htmlFor="subject" className={fieldLabel}>Tiêu đề</label>
        <input id="subject" maxLength={200} aria-invalid={!!errors.subject} aria-describedby={errors.subject ? 'subject-err' : undefined} className={field} {...register('subject')} />
        {errors.subject && <FieldError id="subject-err" text={errors.subject.message} />}
      </div>
      <div className="flex flex-col gap-1.5">
        <label htmlFor="message" className={fieldLabel}>Nội dung</label>
        <textarea id="message" rows={5} maxLength={2000} aria-invalid={!!errors.message} aria-describedby={errors.message ? 'message-err' : undefined} className={field} {...register('message')} />
        {errors.message && <FieldError id="message-err" text={errors.message.message} />}
      </div>
      {activeId !== null && (
        <p role="alert" className="font-bold text-danger-fg">
          Bạn đang có ticket chưa đóng, hãy nhắn tiếp trong đó.{' '}
          {activeId > 0 && <Link to={`/ho-so/ticket/${activeId}`} className="underline">Xem ticket</Link>}
        </p>
      )}
      {serverError && <p role="alert" className="font-bold text-danger-fg">{serverError}</p>}
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={create.isPending} className={pillPrimary}>{create.isPending ? 'Đang gửi...' : 'Gửi yêu cầu'}</button>
        <Link to="/ho-so/ticket" className={pillNeutral}>Ticket của tôi</Link>
      </div>
    </form>
  )
}

// FR-SUP-02: học viên đã đăng nhập tạo ticket. Phần Cam trả lời FAQ (FR-SUP-01) chờ BQ-09.
export function SupportPage() {
  const info = useSupportInfo()
  const tickets = useMyTickets()
  const active = tickets.data?.find((t) => t.status !== 'CLOSED')
  return (
    <div className="flex flex-col gap-5">
      <Header title="Gặp nhân viên hỗ trợ" sub="Nhân viên sẽ xem yêu cầu và trả lời bạn tại đây." />
      {info.isError ? <BlockError onRetry={() => void info.refetch()} /> : info.isPending ? <Skeleton className="h-28" /> : <InfoCard info={info.data} />}
      {tickets.isError ? <BlockError onRetry={() => void tickets.refetch()} /> : tickets.isPending ? <Skeleton className="h-64" /> : active ? (
        <section className={card}>
          <h2 className="text-lg font-black text-ink">Bạn đang có một ticket chưa đóng</h2>
          <p className="font-semibold text-ink-secondary">{active.subject}</p>
          <div><Link to={`/ho-so/ticket/${active.id}`} className={pillPrimary}>Xem ticket</Link></div>
        </section>
      ) : <NewTicketForm />}
    </div>
  )
}
