import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { Button, Card, Field, Label } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { FieldError } from '../AdminDialog'
import { detailsOf } from '../cms/questions/util'
import { WriteError } from '../ui'
import { placementWrites, usePlacementWrite, type SpeakingPart } from './api'
import { ConfirmDialog } from './ConfirmDialog'
import { GradePanel, type GradePanelProps } from './GradePanel'
import { QuestionContent } from './QuestionContent'
import { isRoomUrl, ROOM_ERROR } from './roomUrl'
import { vnFull } from './vnTime'

// Chỉ link https mới thành liên kết; giá trị lạ từ máy chủ hiện dạng chữ.
const RoomLink = ({ url }: { url: string }) =>
  isRoomUrl(url) ? (
    <a href={url} target="_blank" rel="noopener noreferrer" className="break-all font-bold text-brand-strong underline">{url}</a>
  ) : (
    <span className="break-all">{url}</span>
  )

// Mời vào phòng, đánh vắng (người đang giữ); duyệt, hẹn lại (chưa ai giữ cũng được, D-263). Chỉ khi chưa có band.
// Luôn dựng để lỗi còn hiện khi người khác vừa nhận.
function Room({ attemptId, sessionId, part, onAbsent }: { attemptId: number; sessionId: number | null; part: SpeakingPart; onAbsent: () => void }) {
  const invite = usePlacementWrite()
  const share = usePlacementWrite()
  const decline = usePlacementWrite()
  const requested = !!part.requestedAt
  const canAct = requested ? !part.holder || part.mine : part.mine
  const box = useRef<HTMLDivElement>(null)
  // Nút đổi hoặc biến mất sau lệnh: giữ focus trong thẻ.
  const refocus = () => box.current?.focus()
  // null = chưa sửa: theo link đã mời, chưa mời thì theo link của ca.
  const [typed, setTyped] = useState<string | null>(null)
  const [localError, setLocalError] = useState('')
  const value = typed ?? (part.invitedAt ? part.roomUrl : part.sessionRoomUrl) ?? ''
  const edit = (v: string) => {
    setTyped(v)
    setLocalError('')
    invite.reset()
    share.reset()
    decline.reset()
  }
  const failed = invite.error ?? share.error ?? decline.error
  const roomError =
    localError ||
    (detailsOf(failed).roomUrl as string | undefined) ||
    (failed instanceof ApiError && failed.code === 'placement_room_url_invalid' ? failed.message : undefined)
  const room = () => {
    const url = value.trim()
    if (url && !isRoomUrl(url)) {
      setLocalError(ROOM_ERROR)
      return undefined
    }
    return url || null
  }
  const send = (write: typeof invite, call: (url: string | null) => Promise<unknown>) => {
    const url = room()
    if (url === undefined) return
    write.mutateAsync(() => call(url)).then(() => setTyped(null), () => {}).finally(refocus)
  }
  const busy = invite.isPending || share.isPending || decline.isPending

  return (
    <div ref={box} tabIndex={-1} className="flex flex-col gap-2">
      {canAct && (
        <>
          <Label htmlFor="g-room">Link phòng Nói</Label>
          <Field id="g-room" type="url" value={value} disabled={busy} onChange={(e) => edit(e.target.value)} aria-invalid={!!roomError} aria-describedby={roomError ? 'g-room-err' : undefined} />
          <FieldError id="g-room-err" message={roomError} />
        </>
      )}
      {failed != null && !roomError && <WriteError error={failed} hideDetails />}
      {share.isSuccess && <p role="status" className="text-[13px] font-bold text-success-fg">Đã lưu cho ca.</p>}
      {decline.isSuccess && !requested && <p role="status" className="text-[13px] font-bold text-success-fg">Đã hẹn ca khác.</p>}
      {canAct && (
        <div className="flex flex-wrap gap-2">
          <Button variant="primary" disabled={busy} onClick={() => send(invite, (url) => placementWrites.invite(attemptId, url))}>
            {requested ? 'Duyệt' : part.invitedAt ? 'Mời lại' : 'Mời vào thi'}
          </Button>
          {sessionId != null && part.mine && (
            <Button disabled={busy} onClick={() => send(share, (url) => placementWrites.setRoom(sessionId, url))}>
              Dùng cho cả ca
            </Button>
          )}
          {requested ? (
            <Button disabled={busy} onClick={() => decline.mutateAsync(() => placementWrites.decline(attemptId)).then(() => {}, () => {}).finally(refocus)}>
              Hẹn ca khác
            </Button>
          ) : (
            <Button variant="danger" disabled={busy} onClick={onAbsent}>
              Vắng
            </Button>
          )}
        </div>
      )}
    </div>
  )
}

type Props = Pick<GradePanelProps, 'onDirty'> & { attemptId: number; name: string; part: SpeakingPart }

export function SpeakingPanel({ attemptId, name, part, onDirty }: Props) {
  // Đề không đổi: giữ bản đầu để tự làm mới không đổi URL ảnh ký sẵn.
  const [{ questions, groups }] = useState({ questions: part.questions, groups: part.groups })
  const [asking, setAsking] = useState(false)
  const absent = usePlacementWrite()
  const { hash } = useLocation()
  const top = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (hash === '#noi') top.current?.scrollIntoView?.()
  }, [hash])
  const vacant = !!part.absentAt && part.band == null

  return (
    <div ref={top} className="scroll-mt-20">
      <GradePanel
        id="noi"
        label="Nói"
        part={part}
        canClaim={part.available || vacant}
        absent={vacant}
        claim={() => placementWrites.claimSpeaking(attemptId)}
        release={() => placementWrites.releaseSpeaking(attemptId)}
        grade={(body) => placementWrites.gradeSpeaking(attemptId, body)}
        onDirty={onDirty}
      >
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
        <Card title="Phòng thi">
          <div className="flex flex-col gap-3 text-[14px] text-ink">
            <p className="text-[13px] font-semibold text-ink-secondary">Phòng chung thì bật phòng chờ để người sau không nghe được đề.</p>
            {part.retake && <p className="font-bold">Thi lại Nói.</p>}
            {vacant && <p className="font-bold text-danger-fg">Vắng lúc {vnFull(part.absentAt)}. Khách tới muộn thì bấm Nhận chấm để thi tiếp.</p>}
            {part.requestedAt && <p className="font-bold text-brand-strong">Xin thi ngay lúc {vnFull(part.requestedAt)}.</p>}
            {!part.available && !part.requestedAt && !vacant && part.band == null && <p className="font-semibold text-ink-secondary">{part.sessionId == null ? 'Khách chưa hẹn thi Nói.' : 'Chưa tới giờ thi Nói.'}</p>}
            {part.invitedAt && <p>Đã mời lúc {vnFull(part.invitedAt)}. {part.roomUrl ? <RoomLink url={part.roomUrl} /> : 'Không kèm link.'}</p>}
            {!part.invitedAt && part.sessionRoomUrl && <p>Phòng của ca: <RoomLink url={part.sessionRoomUrl} /></p>}
            {part.band == null && <Room attemptId={attemptId} sessionId={part.sessionId} part={part} onAbsent={() => setAsking(true)} />}
          </div>
        </Card>
      </GradePanel>
      {asking && (
        <ConfirmDialog
          title="Đánh vắng?"
          subtitle={name}
          confirmLabel="Vắng"
          busy={absent.isPending}
          error={absent.error}
          onClose={() => setAsking(false)}
          onConfirm={() => absent.mutate(() => placementWrites.absent(attemptId), { onSuccess: () => setAsking(false) })}
        >
          Người này phải xin thi lại hoặc chọn ca khác. Điểm Viết được giữ.
        </ConfirmDialog>
      )}
    </div>
  )
}
