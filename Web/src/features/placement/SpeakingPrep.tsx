import { useQuery } from '@tanstack/react-query'
import { pillNeutral } from '../practice/questions/ui'
import { TABLE_HTML } from '../practice/html'
import { QuestionStem } from '../practice/QuestionStem'
import { fetchSpeaking } from './api'
import { inlineMessage } from './errors'
import type { AttemptRef, PlacementGroup, PlacementQuestion } from './types'

// Đề Nói: chỉ dựng sau khi đã nộp Viết nên không bị gọi sớm; giữ nguyên qua các chặng Nói nên không tải lại.
export function SpeakingQuestions({ attempt }: { attempt: AttemptRef }) {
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
