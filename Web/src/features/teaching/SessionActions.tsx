import { useState } from 'react'
import { Link } from 'react-router'
import { WriteError } from '../admin/ui'
import { base } from './format'
import { useCancelSession, type ScheduleItem } from './scheduleApi'
import { isCancelled, ymd } from './scheduleFormat'
import { btnOutline, Confirm } from './ui'

export const sessionPath = (i: ScheduleItem, sub: string) => `${base}/lich/${i.classId}/${i.id}/${sub}?ngay=${ymd(new Date(i.startsAt))}`

// Điểm danh, sửa, hủy một buổi. Buổi đã điểm danh bị khóa giờ và hủy (backend 409 session_attended).
export function SessionActions({ i }: { i: ScheduleItem }) {
  const [asking, setAsking] = useState(false)
  const cancel = useCancelSession()
  if (isCancelled(i)) return null
  const run = () => cancel.mutate({ classId: i.classId, id: i.id }, { onSuccess: () => setAsking(false) })
  return (
    <>
      <Link to={sessionPath(i, 'diem-danh')} className={btnOutline}>Điểm danh</Link>
      {i.marked ? (
        <p className="self-center text-sm font-semibold text-ink-secondary">Buổi đã điểm danh, không đổi giờ hoặc hủy được.</p>
      ) : (
        <>
          <Link to={sessionPath(i, 'sua')} className={btnOutline}>Sửa</Link>
          <button type="button" className={btnOutline} onClick={() => (cancel.reset(), setAsking(true))}>Hủy buổi</button>
        </>
      )}
      {asking && (
        <Confirm
          title="Hủy buổi học?"
          body="Học viên sẽ thấy buổi này ở trạng thái Đã hủy trong lịch lớp."
          busy={cancel.isPending}
          error={cancel.isError && <WriteError error={cancel.error} onRetry={run} />}
          onYes={run}
          onNo={() => setAsking(false)}
          yes="Hủy buổi"
        />
      )}
    </>
  )
}
