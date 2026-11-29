import { PageHead, Section } from '../admin/ui'
import { fmtTime } from '../teaching/format'
import { Gate, useNum } from '../teaching/ui'
import { useHistory } from './api'
import { BackLink, classPath, Empty, MEMBER_STATUS, Row, Rows } from './ui'

// Figma gv-hist: các lần xếp, chuyển, rút lớp của một học viên kèm người thực hiện.
export function HistoryPage() {
  const classId = useNum('id')
  const q = useHistory(useNum('userId'))
  return (
    <>
      <BackLink to={classPath(classId)}>Về chi tiết lớp</BackLink>
      <PageHead kicker="Giáo vụ" title="Lịch sử xếp/chuyển lớp" sub="Thay đổi theo thời gian của học viên." />
      <Gate q={q}>
        {(rows) => (
          <Section title="Thay đổi">
            {rows.length === 0 && <Empty text="Học viên chưa từng được xếp lớp." />}
            <Rows>
              {rows.map((h, i) => (
                <Row key={i}>
                  <span className="flex-1">
                    <strong className="block font-black">{h.className}</strong>
                    <span className="text-ink-secondary">{MEMBER_STATUS[h.status] ?? h.status}</span>
                  </span>
                  <span className="flex-1 font-semibold">
                    Vào {fmtTime(h.joinedAt)}
                    <span className="block text-ink-secondary">Người xếp vào: {h.joinedByName ?? '—'}</span>
                  </span>
                  <span className="flex-1 font-semibold">
                    {h.leftAt ? `Rời ${fmtTime(h.leftAt)}` : 'Chưa rời lớp'}
                    <span className="block text-ink-secondary">Người chuyển đi/rút: {h.leftByName ?? '—'}</span>
                  </span>
                </Row>
              ))}
            </Rows>
          </Section>
        )}
      </Gate>
    </>
  )
}
