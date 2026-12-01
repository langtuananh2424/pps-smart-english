import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useParams } from 'react-router'
import { z } from 'zod'
import { FieldError } from '../../auth/AuthShell'
import { applyApiError } from '../../auth/formErrors'
import { ApiError } from '../../lib/api'
import { BlockError, Skeleton } from '../home/BlockState'
import { field, fieldLabel } from '../practice/questions/ui'
import { closeTicket, formatTime, sendMessage, STATUS_LABEL, useSupportInfo, useTicketChat, type TicketDetail } from './api'
import { BackLink, card, Header, InfoCard, pillNeutral, pillPrimary } from './ui'

const schema = z.object({ body: z.string().trim().min(1, 'Vui lòng nhập tin nhắn').max(2000, 'Tối đa 2000 ký tự') })
type Values = z.infer<typeof schema>

function Composer({ id, closed }: { id: number; closed: boolean }) {
  const qc = useQueryClient()
  const [serverError, setServerError] = useState('')
  const send = useMutation({ mutationFn: (body: string) => sendMessage(id, body), onSuccess: () => qc.invalidateQueries({ queryKey: ['support', 'ticket', id] }) })
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { body: '' } })
  const onSubmit = async (v: Values) => {
    setServerError('')
    try {
      await send.mutateAsync(v.body)
      reset()
    } catch (e) {
      setServerError(applyApiError(e, setError, ['body']))
    }
  }
  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className={card}>
      <label htmlFor="body" className={fieldLabel}>{closed ? 'Nhắn tiếp để mở lại ticket' : 'Nhập tin nhắn'}</label>
      <textarea id="body" rows={3} maxLength={2000} aria-invalid={!!errors.body} aria-describedby={errors.body ? 'body-err' : undefined} className={field} {...register('body')} />
      {errors.body && <FieldError id="body-err" text={errors.body.message} />}
      {serverError && <p role="alert" className="font-bold text-danger-fg">{serverError}</p>}
      <div><button type="submit" disabled={send.isPending} className={pillPrimary}>{send.isPending ? 'Đang gửi...' : 'Gửi tin nhắn'}</button></div>
    </form>
  )
}

function Messages({ d }: { d: TicketDetail }) {
  return (
    <ul role="log" aria-live="polite" aria-label="Tin nhắn" className="flex flex-col gap-2">
      {d.messages.map((m) => (
        <li key={m.id} className={`rounded-md border border-line-brand p-3 ${m.fromStaff ? 'bg-[#eaf1f4]' : 'bg-input'}`}>
          <p className="flex justify-between gap-2 text-sm font-extrabold text-ink">
            <span>{m.fromStaff ? 'Nhân viên hỗ trợ' : 'Bạn'}</span>
            <time dateTime={m.createdAt} className="font-semibold text-ink-secondary">{formatTime(m.createdAt)}</time>
          </p>
          <p className="mt-1 whitespace-pre-wrap break-words font-semibold text-ink-secondary">{m.body}</p>
        </li>
      ))}
    </ul>
  )
}

// FR-SUP-02: chi tiết ticket kèm trò chuyện (polling 5 s trong useTicketChat).
export function TicketPage() {
  const id = Number(useParams().id)
  const qc = useQueryClient()
  const chat = useTicketChat(id)
  const info = useSupportInfo()
  const close = useMutation({
    mutationFn: () => closeTicket(id),
    onSuccess: (t) => qc.setQueryData<TicketDetail>(['support', 'ticket', id], (p) => p && { ...p, ticket: t }),
  })
  if (chat.isError) {
    const gone = chat.error instanceof ApiError && chat.error.status === 404
    return gone ? <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy ticket. <BackLink to="/ho-so/ticket">Ticket của tôi</BackLink></p> : <BlockError onRetry={() => void chat.refetch()} />
  }
  if (chat.isPending) return <Skeleton className="h-64" />
  const { ticket } = chat.data
  const closed = ticket.status === 'CLOSED'
  return (
    <div className="flex flex-col gap-4">
      <Header title={ticket.subject} sub={`Trạng thái: ${STATUS_LABEL[ticket.status]}${ticket.assigned && !closed ? ' · Đã có nhân viên nhận xử lý' : ''}`} />
      {!closed && info.data && !info.data.inHours && <InfoCard info={info.data} />}
      <Messages d={chat.data} />
      <Composer id={id} closed={closed} />
      {close.isError && <p role="alert" className="font-bold text-danger-fg">Không đóng được ticket, vui lòng thử lại.</p>}
      <div className="flex flex-wrap items-center gap-3">
        {!closed && <button type="button" onClick={() => close.mutate()} disabled={close.isPending} className={pillNeutral}>Đóng ticket</button>}
        <BackLink to="/ho-so/ticket">Ticket của tôi</BackLink>
      </div>
    </div>
  )
}
