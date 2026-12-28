import { GroupPassage } from '../practice/GroupPassage'
import type { Marks } from '../practice/marks'
import { SplitHandle, splitCols } from '../practice/SplitHandle'
import { GroupAudio } from '../practice/listening/GroupAudio'
import { PartQuestions, type PartQuestionsProps } from './PartQuestions'
import { QuestionSheet } from './QuestionSheet'
import { SessionAudio } from './SessionAudio'
import type { AttemptRef } from './types'

interface Props extends PartQuestionsProps {
  attemptId: number
  listen?: AttemptRef // ca thi đặt số lần nghe (D-265)
  onListened?: () => void
  marks?: Marks
  onMarks: (groupId: number, m: Marks) => void
}

// Một Part: audio cố định trên đầu; có bài đọc thì hai cột (điện thoại: khung câu hỏi ở dưới), không thì một cột cuộn.
export function PartView({ attemptId, listen, onListened, marks, onMarks, ...questions }: Props) {
  const { part, disabled } = questions
  const shared = part.group
  const content = <PartQuestions {...questions} />
  // Bảng cần rộng hơn phiếu và câu thường.
  const wide = part.sections.some((s) => s.group?.layout?.kind === 'TABLE')
  return (
    <>
      {listen && shared?.hasAudio && (
        <div className="shrink-0 px-3 pb-2 md:px-5">
          <SessionAudio key={shared.id} attempt={listen} group={shared} disabled={disabled} onFinished={onListened} />
        </div>
      )}
      {!listen && shared?.audioUrl && (
        <div className="shrink-0 px-3 pb-2 md:px-5">
          <GroupAudio key={shared.id} attemptId={attemptId} group={shared} mode="FREE" src={shared.audioUrl} disabled={disabled} />
        </div>
      )}
      {shared?.passageHtml ? (
        <div className={`flex min-h-0 flex-1 flex-col md:grid md:grid-rows-1 md:px-5 md:pb-3 ${splitCols}`}>
          <section aria-label="Bài đọc" tabIndex={0} className="min-h-0 flex-1 overflow-y-auto bg-surface md:rounded-[20px] [&>section]:border-0">
            <GroupPassage group={shared} variant="ielts" marks={marks} onMarks={(m) => onMarks(shared.id, m)} />
          </section>
          <SplitHandle />
          <QuestionSheet>{content}</QuestionSheet>
        </div>
      ) : (
        <div className="min-h-0 flex-1 overflow-y-auto px-3 pb-7 pt-1 md:px-5">
          <div className={`mx-auto ${wide ? 'max-w-[1080px]' : 'max-w-[860px]'}`}>{content}</div>
        </div>
      )}
    </>
  )
}
