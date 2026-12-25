import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { ApiError } from '../../lib/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { resolveLink } from './api'
import { inlineMessage } from './errors'
import { Intro } from './Intro'
import { panelCard } from './Shell'
import type { Contact } from './types'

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
          test={{ ...link.data, id: link.data.testId }}
          isGuest={isGuest}
          contact={contact}
          retake={false}
          starting={starting}
          error={error}
          writingSec={(link.data.questionsBySkill.WRITING ?? 0) > 0 ? link.data.writingTimeLimitSec : undefined}
          speaking={(link.data.questionsBySkill.SPEAKING ?? 0) > 0}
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
