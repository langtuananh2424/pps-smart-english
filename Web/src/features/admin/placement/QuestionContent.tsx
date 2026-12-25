import { GroupPassage } from '../../practice/GroupPassage'
import { PromptText, QuestionMediaList } from '../../practice/QuestionStem'
import type { BankGroup } from '../../practice/types'
import type { SpeakingQuestion, WritingQuestion } from './api'

// Đề của một câu chấm tay: hướng dẫn và ngữ liệu của nhóm, rồi nội dung câu.
export function QuestionContent({ q, group }: { q: WritingQuestion | SpeakingQuestion; group?: BankGroup }) {
  const p = q.payload as { task?: string; prompt?: string; cueCard?: string[] } | null | undefined
  return (
    <>
      {group?.instruction && <p className="whitespace-pre-wrap break-words">{group.instruction}</p>}
      {group?.passageHtml && <GroupPassage group={group} />}
      {q.instruction && <p className="whitespace-pre-wrap break-words">{q.instruction}</p>}
      {!q.prompt && !q.promptHtml && !p && <p className="text-ink-muted">Câu này đã bị gỡ khỏi đề.</p>}
      {/* Câu Nói: prompt chữ thường trùng đề trong payload thì chỉ hiện một lần. */}
      {(q.promptHtml || q.prompt !== p?.prompt) && <PromptText question={q} />}
      {(p?.task || p?.prompt) && <p className="whitespace-pre-wrap break-words">{p.task || p.prompt}</p>}
      {p?.cueCard && (
        <ul aria-label="Thẻ gợi ý" className="list-disc rounded-[8px] bg-page py-2 pl-7 pr-3">
          {p.cueCard.map((c, i) => <li key={i} className="break-words">{c}</li>)}
        </ul>
      )}
      <QuestionMediaList question={q} />
    </>
  )
}
