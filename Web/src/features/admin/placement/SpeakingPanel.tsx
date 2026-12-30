import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation } from 'react-router'
import { Button, Card, Field, Label } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { FieldError } from '../AdminDialog'
import { detailsOf } from '../cms/questions/util'
import { WriteError } from '../ui'
import { placementWrites, usePlacementWrite, type SpeakingPart } from './api'
import { GradePanel, type GradePanelProps } from './GradePanel'
import { QuestionContent } from './QuestionContent'
import { RoomLink } from './RoomLink'
import { isRoomUrl, ROOM_ERROR } from './roomUrl'

// Link phòng dùng chung cả ca (D-263).
function RoomForm({ sessionId, roomUrl }: { sessionId: number; roomUrl: string | null }) {
  const write = usePlacementWrite()
  // null = chưa sửa, theo máy chủ; đang gõ thì tự làm mới không ghi đè.
  const [typed, setTyped] = useState<string | null>(null)
  const [localError, setLocalError] = useState('')
  const value = typed ?? roomUrl ?? ''
  const error =
    localError ||
    (detailsOf(write.error).roomUrl as string | undefined) ||
    (write.error instanceof ApiError && write.error.code === 'placement_room_url_invalid' ? write.error.message : undefined)
  const submit = (e: FormEvent) => {
    e.preventDefault()
    const url = value.trim()
    if (url && !isRoomUrl(url)) return setLocalError(ROOM_ERROR)
    write.mutateAsync(() => placementWrites.setRoom(sessionId, url || null)).then(() => setTyped(null), () => {})
  }

  return (
    <form noValidate onSubmit={submit} className="flex flex-col gap-1.5">
      <Label htmlFor="g-room">Link phòng của ca</Label>
      <div className="flex flex-col gap-2 sm:flex-row">
        <Field
          id="g-room"
          type="url"
          className="min-w-0 flex-1"
          value={value}
          readOnly={write.isPending}
          onChange={(e) => {
            setTyped(e.target.value)
            setLocalError('')
            write.reset()
          }}
          aria-invalid={!!error}
          aria-describedby={error ? 'g-room-err' : undefined}
        />
        <Button type="submit" disabled={write.isPending}>
          Lưu link
        </Button>
      </div>
      <FieldError id="g-room-err" message={error} />
      {write.isError && !error && <WriteError error={write.error} hideDetails />}
      {write.isSuccess && <p role="status" className="text-[13px] font-bold text-success-fg">Đã lưu cho ca.</p>}
    </form>
  )
}

type Props = Pick<GradePanelProps, 'onDirty'> & { attemptId: number; sessionId: number | null; part: SpeakingPart; cefr: boolean }

export function SpeakingPanel({ attemptId, sessionId, part, cefr, onDirty }: Props) {
  // Đề không đổi: giữ bản đầu để tự làm mới không đổi URL ảnh ký sẵn.
  const [{ questions, groups }] = useState({ questions: part.questions, groups: part.groups })
  const { hash } = useLocation()
  const top = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (hash === '#noi') top.current?.scrollIntoView?.()
  }, [hash])

  return (
    <div ref={top} className="scroll-mt-20">
      <GradePanel
        id="noi"
        label="Nói"
        part={part}
        cefr={cefr}
        claim={() => placementWrites.claimSpeaking(attemptId)}
        release={() => placementWrites.releaseSpeaking(attemptId)}
        grade={(body) => placementWrites.gradeSpeaking(attemptId, body)}
        onDirty={onDirty}
      >
        <Card title="Phòng thi">
          <div className="flex flex-col gap-3 text-[14px] text-ink">
            <p>{part.roomUrl ? <RoomLink url={part.roomUrl} /> : 'Chưa có link phòng.'}</p>
            <p className="text-[13px] font-semibold text-ink-secondary">Bật phòng chờ của Meet hoặc Zoom để gọi từng người.</p>
            {sessionId != null && <RoomForm sessionId={sessionId} roomUrl={part.roomUrl} />}
          </div>
        </Card>
        <Card title="Đề Nói">
          <div className="flex flex-col gap-4 text-[14px] text-ink">
            {questions.map((q, i) => (
              <section key={q.id} aria-label={`Câu Nói ${i + 1}`} className="flex min-w-0 flex-col gap-2">
                {q.payload?.part != null && q.payload.part !== questions[i - 1]?.payload?.part && <h3 className="font-extrabold">Part {q.payload.part}</h3>}
                <QuestionContent q={q} group={q.groupId === questions[i - 1]?.groupId ? undefined : groups?.find((g) => g.id === q.groupId)} />
              </section>
            ))}
          </div>
        </Card>
      </GradePanel>
    </div>
  )
}
