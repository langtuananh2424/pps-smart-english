import { useState, type FormEvent } from 'react'
import { Button, ButtonLink, Field, Label, Select } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { AdminDialog, confirmDiscard, FieldError } from '../AdminDialog'
import { useBankDetail, usePlacementBanks } from '../cms/exams/api'
import { detailsOf } from '../cms/questions/util'
import { Loading, RetryError, WriteError } from '../ui'
import { placementWrites, usePlacementWrite, type PlacementSession } from './api'
import { CopyLink } from './CopyLink'
import { isRoomUrl, ROOM_ERROR } from './roomUrl'
import { fullOrder } from './sessionCells'
import { SkillOrder } from './SkillOrder'
import { fromVn, vnClock, vnDate } from './vnTime'

const DEFAULT_PEOPLE = 10
const MAX_PEOPLE = 1000
const DEFAULT_LISTENS = 1
const MAX_LISTENS = 10
const DEFAULT_DAYS = 30
// Mã lỗi máy chủ không kèm details thì gắn vào đúng ô.
const CODE_FIELD: Record<string, string> = { placement_room_url_invalid: 'roomUrl', placement_session_capacity: 'maxUses' }

function initialValues(s: PlacementSession | null) {
  const expires = s ? s.expiresAt : new Date(Date.now() + DEFAULT_DAYS * 86_400_000)
  return {
    name: s?.name ?? '',
    testId: s ? String(s.testId) : '',
    room: s?.roomUrl ?? '',
    maxUses: String(s?.maxUses ?? DEFAULT_PEOPLE),
    listens: String(s?.listenLimit ?? DEFAULT_LISTENS),
    date: vnDate(expires),
    time: vnClock(expires),
    order: fullOrder(s?.skillOrder),
    skills: s?.skills ? fullOrder().filter((k) => s.skills!.includes(k)) : null, // null = bật hết
  }
}

// FR-ADM-06 (D-263): tạo, sửa ca thi; tạo xong hiện ngay link làm bài.
// Tên ô trên form khác khóa lỗi của máy chủ.
const ERROR_KEY: Record<string, string> = { room: 'roomUrl', listens: 'listenLimit', date: 'expiresAt', time: 'expiresAt' }

export function SessionDialog({ session, onClose }: { session: PlacementSession | null; onClose: () => void }) {
  const banks = usePlacementBanks()
  const write = usePlacementWrite<PlacementSession>()
  const [initial] = useState(() => initialValues(session))
  const [v, setV] = useState(initial)
  const [local, setLocal] = useState<Record<string, string>>({})
  const detail = useBankDetail(v.testId)
  const present = detail.data && new Set(detail.data.questions.map((q) => q.skill))
  const set = (k: Exclude<keyof typeof initial, 'order' | 'skills'>) => (e: { target: { value: string } }) => {
    setV((x) => ({ ...x, [k]: e.target.value, ...(k === 'testId' && { skills: null }) }))
    setLocal((x) => ({ ...x, [ERROR_KEY[k] ?? k]: '' })) // đang sửa thì bỏ lỗi cũ của ô
  }
  const toggle = (skill: string, on: boolean) => {
    setV((x) => {
      const next = fullOrder().filter((s) => (s === skill ? on : (x.skills?.includes(s) ?? true)))
      // Bật lại đủ thì về null để không bị coi là đã sửa.
      return { ...x, skills: present && [...present].every((s) => next.includes(s)) && !initial.skills ? null : next }
    })
    setLocal((x) => ({ ...x, skills: '' }))
  }
  const coded = write.error instanceof ApiError ? CODE_FIELD[write.error.code] : undefined
  const errors: Record<string, unknown> = { ...(coded ? { [coded]: (write.error as ApiError).message } : {}), ...detailsOf(write.error), ...local }
  const err = (k: string) => errors[k] as string | undefined
  const aria = (k: string, id: string, hint?: string) => ({ 'aria-invalid': !!err(k), 'aria-describedby': err(k) ? `${id}-err` : hint })
  const busy = write.isPending
  const created = !session ? write.data : undefined
  const close = () => confirmDiscard(!created && JSON.stringify(v) !== JSON.stringify(initial)) && onClose()

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const name = v.name.trim()
    const room = v.room.trim()
    const people = Number(v.maxUses)
    // Hạn không đổi thì giữ nguyên: ca đã hết hạn vẫn sửa được link phòng.
    const same = !!session && v.date === initial.date && v.time === initial.time
    const expires = same ? new Date(session.expiresAt) : fromVn(v.date, v.time)
    const bad: Record<string, string> = {}
    if (!name) bad.name = 'Nhập tên ca'
    if (!v.testId) bad.testId = 'Chọn đề'
    if (room && !isRoomUrl(room)) bad.roomUrl = ROOM_ERROR
    if (!/^\d+$/.test(v.maxUses.trim()) || people > MAX_PEOPLE) bad.maxUses = `Số người từ 0 đến ${MAX_PEOPLE}`
    else if (session && people > 0 && people < session.usedCount) bad.maxUses = `Đã có ${session.usedCount} người dùng`
    if (!/^\d+$/.test(v.listens.trim()) || Number(v.listens) > MAX_LISTENS) bad.listenLimit = `Nhập từ 0 đến ${MAX_LISTENS}`
    if (!same && !(expires.getTime() > Date.now())) bad.expiresAt = 'Hạn phải ở tương lai'
    const skills = present && v.order.filter((s) => present.has(s) && (v.skills?.includes(s) ?? true))
    if (skills && !skills.length) bad.skills = 'Chọn ít nhất 1 kỹ năng'
    setLocal(bad)
    if (Object.keys(bad).length) return
    // Không đổi lựa chọn thì không gửi: chi tiết đề có thể đã cũ, gửi lên sẽ biến ca đủ thành ca thiếu kỹ năng.
    const chosen = skills && JSON.stringify(v.skills) !== JSON.stringify(initial.skills) && { skills }
    // Ngữ pháp ít đề có: không có thì bỏ khỏi thứ tự cho gọn. Kỹ năng khác giữ chỗ để thêm câu sau.
    const body = { name, roomUrl: room || null, maxUses: people, expiresAt: same ? session.expiresAt : expires.toISOString(), skillOrder: v.order.filter((s) => s !== 'GRAMMAR' || !present || present.has(s)), listenLimit: Number(v.listens), ...chosen }
    write.mutate(
      () => placementWrites.saveSession(session?.id ?? null, session ? body : { ...body, testId: Number(v.testId) }),
      session ? { onSuccess: onClose } : undefined,
    )
  }

  if (created) {
    return (
      <AdminDialog title="Đã tạo ca" onClose={onClose}>
        {created.url && <CopyLink url={created.url} />}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <ButtonLink to={`/quan-tri/dau-vao/ca-thi/${created.id}`} onClick={onClose}>
            Chi tiết
          </ButtonLink>
          <Button onClick={onClose}>Đóng</Button>
        </div>
      </AdminDialog>
    )
  }

  const tests = banks.data?.filter((b) => b.status === 'PUBLISHED') ?? []
  return (
    <AdminDialog title={session ? 'Sửa ca thi' : 'Tạo ca thi'} onClose={close} busy={busy}>
      {!session && banks.isPending ? (
        <Loading text="Đang tải đề…" />
      ) : !session && banks.isError ? (
        <RetryError error={banks.error} onRetry={() => banks.refetch()} title="Không thể tải đề" />
      ) : !session && tests.length === 0 ? (
        <p className="font-semibold text-ink-secondary">Chưa có đề đầu vào đang xuất bản.</p>
      ) : (
        <form noValidate onSubmit={submit} className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ps-name">Tên ca</Label>
            <Field id="ps-name" maxLength={200} value={v.name} onChange={set('name')} {...aria('name', 'ps-name')} />
            <FieldError id="ps-name-err" message={err('name')} />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ps-test">Đề</Label>
            <Select id="ps-test" value={v.testId} onChange={set('testId')} disabled={!!session} {...aria('testId', 'ps-test')}>
              <option value="">Chọn đề</option>
              {session ? <option value={session.testId}>{session.testTitle}</option> : tests.map((t) => <option key={t.id} value={t.id}>{`${t.title} (${t.placementKind})`}</option>)}
            </Select>
            <FieldError id="ps-test-err" message={err('testId')} />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ps-room">Link phòng họp</Label>
            <Field id="ps-room" type="url" value={v.room} onChange={set('room')} {...aria('roomUrl', 'ps-room', 'ps-room-hint')} />
            <p id="ps-room-hint" className="text-xs text-ink-secondary">
              Bật phòng chờ của Meet hoặc Zoom để gọi từng người.
            </p>
            <FieldError id="ps-room-err" message={err('roomUrl')} />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ps-people">Số người</Label>
            <Field id="ps-people" inputMode="numeric" value={v.maxUses} onChange={set('maxUses')} {...aria('maxUses', 'ps-people', 'ps-people-hint')} />
            <p id="ps-people-hint" className="text-xs text-ink-secondary">
              0 là không giới hạn.
            </p>
            <FieldError id="ps-people-err" message={err('maxUses')} />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ps-listens">Số lần nghe</Label>
            <Field id="ps-listens" inputMode="numeric" value={v.listens} onChange={set('listens')} {...aria('listenLimit', 'ps-listens', 'ps-listens-hint')} />
            <p id="ps-listens-hint" className="text-xs text-ink-secondary">
              0 là không giới hạn. {session ? 'Chỉ áp cho người bắt đầu sau khi lưu.' : 'Tạm dừng được, không tua được.'}
            </p>
            <FieldError id="ps-listens-err" message={err('listenLimit')} />
          </div>
          <fieldset className="flex flex-col gap-1.5">
            <legend className="mb-1.5 text-[13px] font-bold text-ink">Hạn dùng link (giờ Việt Nam)</legend>
            <div className="grid grid-cols-2 gap-2">
              <Field type="date" aria-label="Ngày hết hạn" value={v.date} onChange={set('date')} {...aria('expiresAt', 'ps-exp')} />
              <Field type="time" aria-label="Giờ hết hạn" value={v.time} onChange={set('time')} {...aria('expiresAt', 'ps-exp')} />
            </div>
            <FieldError id="ps-exp-err" message={err('expiresAt')} />
          </fieldset>
          <SkillOrder order={v.order} present={present} selected={v.skills} onSelect={toggle} onChange={(order) => setV((x) => ({ ...x, order }))} error={err('skills') ?? err('skillOrder')} />
          {detail.isError && (
            <div role="alert" className="flex flex-wrap items-center gap-3 text-xs font-bold text-danger-fg">
              Không tải được kỹ năng của đề.
              <Button onClick={() => void detail.refetch()}>Thử lại</Button>
            </div>
          )}
          {session && <p className="text-xs text-ink-secondary">Chỉ áp cho người bắt đầu sau khi lưu.</p>}
          {write.error != null && !coded && <WriteError error={write.error} hideDetails />}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button onClick={close} disabled={busy}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" disabled={busy}>
              {session ? 'Lưu' : 'Tạo ca'}
            </Button>
          </div>
        </form>
      )}
    </AdminDialog>
  )
}
