import { useState, type FormEvent } from 'react'
import { Button, Field, Label } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { AdminDialog, confirmDiscard, FieldError } from '../AdminDialog'
import { detailsOf } from '../cms/questions/util'
import { WriteError } from '../ui'
import { placementWrites, usePlacementWrite, type PlacementSession } from './api'
import { isRoomUrl, ROOM_ERROR } from './roomUrl'
import { fromVn, vnClock, vnDate } from './vnTime'

const DEFAULT_CAPACITY = 10
const MAX_CAPACITY = 500

export function SessionDialog({ session, onClose }: { session: PlacementSession | null; onClose: () => void }) {
  const write = usePlacementWrite()
  const [initial] = useState(() =>
    session
      ? { date: vnDate(session.startsAt), start: vnClock(session.startsAt), until: vnClock(session.entryUntil), capacity: String(session.capacity), room: session.roomUrl ?? '' }
      : { date: '', start: '', until: '', capacity: String(DEFAULT_CAPACITY), room: '' },
  )
  const [v, setV] = useState(initial)
  const [local, setLocal] = useState<Record<string, string>>({})
  const set = (k: keyof typeof initial) => (e: { target: { value: string } }) => setV((x) => ({ ...x, [k]: e.target.value }))
  const details = detailsOf(write.error)
  // Máy chủ có thể chỉ trả mã lỗi khi số chỗ thấp hơn số đã chọn: gắn vào đúng ô.
  const capacityCode = write.error instanceof ApiError && write.error.code === 'placement_session_capacity' ? write.error.message : undefined
  const roomCode = write.error instanceof ApiError && write.error.code === 'placement_room_url_invalid' ? write.error.message : undefined
  const errors: Record<string, unknown> = { ...(roomCode ? { roomUrl: roomCode } : {}), ...details, ...(capacityCode ? { capacity: capacityCode } : {}), ...local }
  const err = (k: string) => errors[k] as string | undefined
  const close = () => confirmDiscard(JSON.stringify(v) !== JSON.stringify(initial)) && onClose()
  const busy = write.isPending

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const startsAt = fromVn(v.date, v.start)
    const entryUntil = fromVn(v.date, v.until)
    const capacity = Number(v.capacity)
    const bad: Record<string, string> = {}
    if (!v.date) bad.date = 'Chọn ngày'
    if (!v.start) bad.startsAt = 'Chọn giờ mở'
    if (!v.until) bad.entryUntil = 'Chọn hạn chọn ca'
    else if (entryUntil <= startsAt) bad.entryUntil = 'Hạn chọn ca phải sau giờ mở'
    else if (entryUntil.getTime() <= Date.now()) bad.entryUntil = 'Hạn chọn ca phải ở tương lai'
    if (!/^\d+$/.test(v.capacity.trim()) || capacity < 1 || capacity > MAX_CAPACITY) bad.capacity = `Số chỗ từ 1 đến ${MAX_CAPACITY}`
    else if (session && capacity < session.booked) bad.capacity = `Đã có ${session.booked} người chọn`
    const room = v.room.trim()
    if (room && !isRoomUrl(room)) bad.roomUrl = ROOM_ERROR
    setLocal(bad)
    if (Object.keys(bad).length) return
    write.mutate(() => placementWrites.saveSession(session?.id ?? null, { startsAt: startsAt.toISOString(), entryUntil: entryUntil.toISOString(), capacity, roomUrl: room || null }), { onSuccess: onClose })
  }

  const field = (key: keyof typeof initial, errKey: string, label: string, type: string) => (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={`ps-${key}`}>{label}</Label>
      <Field
        id={`ps-${key}`}
        type={type}
        inputMode={type === 'text' ? 'numeric' : undefined}
        value={v[key]}
        onChange={set(key)}
        aria-invalid={!!err(errKey)}
        aria-describedby={err(errKey) ? `ps-${key}-err` : undefined}
      />
      <FieldError id={`ps-${key}-err`} message={err(errKey)} />
    </div>
  )

  return (
    <AdminDialog title={session ? 'Sửa ca thi Nói' : 'Tạo ca thi Nói'} subtitle="Giờ Việt Nam." onClose={close} busy={busy}>
      <form noValidate onSubmit={submit} className="flex flex-col gap-4">
        {field('date', 'date', 'Ngày', 'date')}
        <div className="grid grid-cols-2 items-start gap-3">
          {field('start', 'startsAt', 'Giờ mở', 'time')}
          {field('until', 'entryUntil', 'Hạn chọn ca', 'time')}
        </div>
        {field('capacity', 'capacity', 'Số chỗ', 'text')}
        {field('room', 'roomUrl', 'Link phòng Nói', 'url')}
        {write.error != null && !capacityCode && !roomCode && <WriteError error={write.error} hideDetails />}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={close} disabled={busy}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={busy}>
            {session ? 'Lưu' : 'Tạo ca'}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
