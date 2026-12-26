import { useState } from 'react'
import { WriteError } from '../admin/ui'
import { Card, DataTable } from '../../components/staff'
import { Confirm } from '../teaching/ui'
import { useWithdraw, type ClassRow, type MemberRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { Empty } from './ui'

// Học viên đang học của lớp: chuyển lớp, rút, xem lịch sử xếp/chuyển (menu ⋯ mỗi dòng).
export function MembersSection({ info, members, onHistory }: { info: ClassRow; members: MemberRow[]; onHistory: (userId: number) => void }) {
  const [move, setMove] = useState<MemberRow | null>(null)
  const [out, setOut] = useState<MemberRow | null>(null)
  const withdraw = useWithdraw(info.id)
  const open = info.status === 'OPEN'
  const active = members.filter((m) => m.status === 'ACTIVE')
  return (
    <Card title={`Học viên đang học (${active.length})`} flush>
      <DataTable
        bare
        caption="Học viên đang học"
        rows={active}
        rowKey={(m) => m.userId}
        twoLine
        empty={<div className="px-4"><Empty text="Lớp chưa có học viên." /></div>}
        rowMenuLabel={(m) => `Thao tác ${m.displayName}`}
        rowMenu={(m) => [
          { label: 'Lịch sử', onSelect: () => onHistory(m.userId) },
          ...(open
            ? [
                { label: 'Chuyển lớp', onSelect: () => setMove(m) },
                { label: 'Rút khỏi lớp', danger: true, onSelect: () => setOut(m) },
              ]
            : []),
        ]}
        columns={[
          {
            key: 'student',
            header: 'Học viên',
            render: (m) => (
              <span>
                <strong className="block">{m.displayName}</strong>
                <span className="text-xs font-normal text-ink-secondary">{m.email}</span>
              </span>
            ),
          },
        ]}
      />
      {move && <PickClassDialog students={[{ userId: move.userId, name: move.displayName }]} courseId={info.courseId} fromClass={info} onClose={() => setMove(null)} />}
      {out && (
        <Confirm
          title="Rút học viên khỏi lớp?"
          body={`${out.displayName} sẽ rời lớp ${info.name}.`}
          busy={withdraw.isPending}
          error={withdraw.isError ? <WriteError error={withdraw.error} /> : undefined}
          yes="Rút học viên"
          onNo={() => {
            withdraw.reset()
            setOut(null)
          }}
          onYes={() => withdraw.mutate(out.userId, { onSuccess: () => setOut(null) })}
        />
      )}
    </Card>
  )
}
