import { useState } from 'react'
import { Link } from 'react-router'
import { Section, WriteError } from '../admin/ui'
import { btnOutline, Confirm } from '../teaching/ui'
import { useWithdraw, type ClassRow, type MemberRow } from './api'
import { PickClassDialog } from './PickClassDialog'
import { classPath, Empty, linkBtn, Row, Rows } from './ui'

// Học viên đang học của lớp: chuyển lớp (gv-move), rút (gv-withdraw), xem lịch sử xếp/chuyển (gv-hist).
export function MembersSection({ info, members }: { info: ClassRow; members: MemberRow[] }) {
  const [move, setMove] = useState<MemberRow | null>(null)
  const [out, setOut] = useState<MemberRow | null>(null)
  const withdraw = useWithdraw(info.id)
  const open = info.status === 'OPEN'
  const active = members.filter((m) => m.status === 'ACTIVE')
  return (
    <Section title={`Học viên đang học (${active.length})`}>
      {active.length === 0 && <Empty text="Lớp chưa có học viên." />}
      <Rows>
        {active.map((m) => (
          <Row key={m.userId}>
            <span className="flex-1">
              <strong className="block font-black">{m.displayName}</strong>
              <span className="text-ink-secondary">{m.email}</span>
            </span>
            <Link to={classPath(info.id, `/hoc-vien/${m.userId}/lich-su`)} aria-label={`Lịch sử của ${m.displayName}`} className={linkBtn}>
              Lịch sử
            </Link>
            {open && (
              <>
                <button type="button" className={btnOutline} onClick={() => setMove(m)} aria-label={`Chuyển lớp ${m.displayName}`}>
                  Chuyển lớp
                </button>
                <button type="button" className={btnOutline} onClick={() => setOut(m)} aria-label={`Rút ${m.displayName}`}>
                  Rút khỏi lớp
                </button>
              </>
            )}
          </Row>
        ))}
      </Rows>
      {move && <PickClassDialog userId={move.userId} courseId={info.courseId} studentName={move.displayName} fromClass={info} onClose={() => setMove(null)} />}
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
    </Section>
  )
}
