import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { TABLE_HTML } from '../practice/html'
import { QuestionStem } from '../practice/QuestionStem'
import { fetchSpeaking } from './api'
import { inlineMessage } from './errors'
import { panelCard } from './Shell'
import type { AttemptRef, Live, PlacementGroup, PlacementQuestion } from './types'

const INVITED_TITLE = 'Đến lượt bạn thi Nói'

// Chỉ mở link https dù máy chủ đã kiểm: chặn javascript:, http:.
function httpsUrl(url: string | null) {
  try {
    return url && new URL(url).protocol === 'https:' ? url : null
  } catch {
    return null
  }
}

// Màn chuẩn bị Nói: trạng thái lời mời và đề. Chỉ dựng sau khi đã nộp Viết nên đề không bị gọi sớm.
export function SpeakingPrep({ attempt, speaking }: { attempt: AttemptRef; speaking: Live['speaking'] }) {
  const invited = !!speaking?.invited
  const room = invited ? httpsUrl(speaking!.roomUrl) : null
  useEffect(() => {
    if (!invited) return
    const previous = document.title
    document.title = INVITED_TITLE // để nhận ra khi đang ở tab khác
    return () => { document.title = previous }
  }, [invited])

  return (
    <>
      <section className={`${panelCard} w-full`}>
        <h1 className="text-2xl font-black text-ink">Thi Nói</h1>
        <p role="status" className={`font-bold ${invited ? 'text-lg text-brand-strong' : 'text-ink-secondary'}`}>
          {!invited ? 'Chờ giáo viên mời thi Nói' : room ? `${INVITED_TITLE}.` : `${INVITED_TITLE}. Giáo viên sẽ hướng dẫn vào phòng.`}
        </p>
        {room && <a href={room} target="_blank" rel="noopener noreferrer" className={`${pillPrimary} inline-flex items-center justify-center`}>Vào phòng</a>}
      </section>
      <SpeakingQuestions attempt={attempt} />
    </>
  )
}

function SpeakingQuestions({ attempt }: { attempt: AttemptRef }) {
  const set = useQuery({
    queryKey: ['placement', 'speaking', attempt.attemptId, attempt.guestToken ?? ''],
    queryFn: () => fetchSpeaking(attempt.attemptId, attempt.guestToken),
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
    refetchOnWindowFocus: false,
  })
  if (set.isPending) return <p role="status" className="text-center font-bold text-ink-secondary">Đang tải đề Nói…</p>
  if (set.isError) {
    return (
      <div role="alert" className="flex flex-col items-center gap-2">
        <p className="font-semibold text-ink-secondary">{inlineMessage(set.error)}</p>
        <button type="button" onClick={() => void set.refetch()} className={pillNeutral}>Tải lại đề Nói</button>
      </div>
    )
  }
  const part = (q: PlacementQuestion) => Number(q.payload?.part ?? 1)
  const parts = [...new Set(set.data.questions.map(part))].sort((a, b) => a - b)
  return (
    <section aria-label="Đề Nói" className="mx-auto flex w-full max-w-2xl flex-col gap-3">
      {parts.map((n) => (
        <div key={n} className="flex min-w-0 flex-col gap-4 rounded-lg border border-line bg-surface p-4 md:p-6">
          <h2 className="text-sm font-extrabold text-brand-strong">Part {n}</h2>
          {set.data.questions.filter((q) => part(q) === n).map((q, i, list) => (
            <Question key={q.id} question={q} group={q.groupId === list[i - 1]?.groupId ? undefined : set.data.groups?.find((g) => g.id === q.groupId)} />
          ))}
        </div>
      ))}
    </section>
  )
}

function Question({ question, group }: { question: PlacementQuestion; group?: PlacementGroup }) {
  const prompt = question.payload?.prompt as string | undefined
  const cue = (question.payload?.cueCard ?? []) as string[]
  return (
    <div className="flex min-w-0 flex-col gap-2">
      {group?.instruction && <p className="whitespace-pre-line font-semibold text-ink-secondary">{group.instruction}</p>}
      {/* passageHtml và promptHtml đã được máy chủ làm sạch */}
      {group?.passageHtml && <div className={`break-words [&_img]:h-auto [&_img]:max-w-full ${TABLE_HTML}`} dangerouslySetInnerHTML={{ __html: group.passageHtml }} />}
      {question.instruction && <p className="whitespace-pre-line font-semibold text-ink-secondary">{question.instruction}</p>}
      <QuestionStem question={question} className="whitespace-pre-line break-words text-lg font-black text-ink" />
      {prompt && prompt !== question.prompt && <p className="whitespace-pre-line break-words font-semibold text-ink">{prompt}</p>}
      {cue.length > 0 && (
        <div className="rounded-md border border-line-brand bg-subtle p-3">
          <p className="text-sm font-extrabold text-brand-ink">Thẻ gợi ý</p>
          <ul className="list-disc break-words pl-5 font-semibold text-ink">{cue.map((c, i) => <li key={i}>{c}</li>)}</ul>
        </div>
      )}
    </div>
  )
}
