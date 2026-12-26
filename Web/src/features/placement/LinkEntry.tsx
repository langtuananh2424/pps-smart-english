import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { ApiError } from '../../lib/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { resolveLink } from './api'
import { inlineMessage } from './errors'
import { Intro, timeLabel } from './Intro'
import { SKILL_LABEL } from './labels'
import { panelCard } from './Shell'
import type { Contact, LinkStep } from './types'

export const isBadLink = (e: unknown) => e instanceof ApiError && e.code === 'placement_link_invalid'

interface Props {
  token: string
  isGuest: boolean
  contact: Contact
  starting: boolean
  error: string | null
  onStart: (testId: number, contact: Contact) => Promise<ApiError | void>
  onDefault: () => void
  resume: ReactNode // nút quay lại bài đang dở trên máy, nếu có
}

// Các phần theo thứ tự của ca thi, kèm số phút; Nói không đặt giờ.
function StepSummary({ steps }: { steps: LinkStep[] }) {
  return (
    <div className="flex w-full flex-col gap-2">
      <ol aria-label="Các phần theo thứ tự" className="flex flex-col gap-2 text-left">
        {steps.map((s, i) => (
          <li key={s.skill} className="flex items-baseline justify-between gap-3 rounded-md bg-subtle px-4 py-2">
            <span className="font-black text-ink">{i + 1}. {SKILL_LABEL[s.skill] ?? s.skill}</span>
            <span className="text-right text-sm font-bold text-ink-secondary">{s.timeLimitSec == null ? 'Thi với giáo viên' : timeLabel(s.timeLimitSec)}</span>
          </li>
        ))}
      </ol>
      <p className="text-sm font-semibold text-ink-secondary">Làm lần lượt từng phần. Đã bấm bắt đầu thì không tạm dừng được.</p>
    </div>
  )
}

// ?link=: vào thẳng form của đề trong link.
export function LinkEntry({ token, isGuest, contact, starting, error, onStart, onDefault, resume }: Props) {
  // Mỗi lần xem link tính vào hạn mức xem đề nên không tự gọi lại.
  const link = useQuery({ queryKey: ['placement', 'link', token], queryFn: () => resolveLink(token), staleTime: Infinity, gcTime: 0, retry: false, refetchOnWindowFocus: false })
  if (link.isPending) return <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang tải…</p>
  const bad = isBadLink(link.error)
  return (
    <div className="flex flex-col gap-4">
      {resume}
      {link.data ? (
        <Intro
          test={link.data}
          summary={<StepSummary steps={link.data.steps} />}
          isGuest={isGuest}
          contact={contact}
          retake={false}
          starting={starting}
          error={error}
          onStart={(who) => onStart(link.data.testId, who)}
        />
      ) : (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">{bad ? 'Link không còn hiệu lực' : 'Chưa mở được link'}</h1>
          {!bad && <p className="font-semibold text-ink-secondary">{inlineMessage(link.error)}</p>}
          {!bad && <button type="button" onClick={() => void link.refetch()} className={pillPrimary}>Thử lại</button>}
          <button type="button" onClick={onDefault} className={pillNeutral}>Làm bài không cần link</button>
        </section>
      )}
    </div>
  )
}
