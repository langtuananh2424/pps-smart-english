import { useState } from 'react'
import { Button, ButtonLink } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { base } from './format'
import { useCancelSession, type ScheduleItem } from './scheduleApi'
import { isCancelled, ymd } from './scheduleFormat'
import { Confirm } from './ui'

export const sessionPath = (i: ScheduleItem, sub: string) => `${base}/lich/${i.classId}/${i.id}/${sub}?ngay=${ymd(new Date(i.startsAt))}`

// Điểm danh, sửa, hủy một buổi. Buổi đã điểm danh bị khóa giờ và hủy (backend 409 session_attended).
export function SessionActions({ i }: { i: ScheduleItem }) {
  const [asking, setAsking] = useState(false)
  const cancel = useCancelSession()
  if (isCancelled(i)) return null
  const run = () => cancel.mutate({ classId: i.classId, id: i.id }, { onSuccess: () => setAsking(false) })
  return (
    <>
      <ButtonLink to={sessionPath(i, 'diem-danh')}>Điểm danh</ButtonLink>
      {i.marked ? (
        <p className="self-center text-xs text-ink-secondary">Buổi đã điểm danh, không đổi giờ hoặc hủy được.</p>
      ) : (
        <>
          <ButtonLink to={sessionPath(i, 'sua')}>Sửa</ButtonLink>
          <Button onClick={() => (cancel.reset(), setAsking(true))}>Hủy buổi</Button>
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
