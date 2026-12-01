import { Link } from 'react-router'
import { useQuota } from '../home/api'
import { VN_TZ } from '../home/format'
import { LoadError, LoadingState, StateCard, stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'

export const day = (iso: string) => new Date(iso).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: VN_TZ })
const card = 'flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6'

// FR-AI-04: ví lượt chấm = lượt định kỳ từng khóa + lượt mua thêm (D-31).
export function WalletPage() {
  const q = useQuota()
  if (q.isPending) return <LoadingState />
  if (q.isError) return <LoadError error={q.error} onRetry={() => void q.refetch()} />
  const { pool, courses } = q.data
  const none = pool + courses.reduce((n, c) => n + c.remaining, 0) === 0
  // "Đã dùng hết" chỉ khi từng có hạn mức; còn lại (không khóa, hạn mức 0) là chưa có lượt.
  const exhausted = none && courses.some((c) => c.quota > 0)
  if (exhausted)
    return (
      <StateCard tone="warn" badge="Hết lượt" title="Bạn đã dùng hết lượt" hint={<><p>Bạn có thể mua thêm lượt hoặc chờ đến kỳ nạp lại.</p><p className="mt-1">Lượt bổ sung sẽ được dùng sau khi lượt định kỳ của khóa đã hết.</p></>}
        actions={<><Link to="/vi-luot/mua-them" className={stateBtnPrimary}>Mua thêm lượt</Link><Link to="/" className={stateBtnSecondary}>Để sau</Link></>} />
    )
  if (none)
    return (
      <StateCard badge="Chưa có lượt" title="Bạn chưa có lượt chấm" hint="Đăng ký khóa học hoặc mua thêm lượt để Cam chấm bài cho bạn."
        actions={<><Link to="/khoa-hoc" className={stateBtnPrimary}>Xem khóa học</Link><Link to="/vi-luot/mua-them" className={stateBtnSecondary}>Mua thêm lượt</Link></>} />
    )
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <h1 className="text-2xl font-black text-ink lg:text-4xl">Ví lượt chấm</h1>
      {courses.map((c) => (
        <section key={c.courseId} aria-label={c.courseTitle} className={card}>
          <h2 className="text-lg font-black text-ink">{c.courseTitle}</h2>
          <p className="font-bold text-ink">Còn {c.remaining}/{c.quota} lượt {c.period === 'MONTH' ? 'tháng' : 'tuần'} này</p>
          <div role="progressbar" aria-label="Lượt còn lại" aria-valuemin={0} aria-valuemax={c.quota} aria-valuenow={c.remaining} className="h-2 overflow-hidden rounded-full bg-muted">
            <div className="h-full bg-brand" style={{ width: `${c.quota > 0 ? Math.round((c.remaining / c.quota) * 100) : 0}%` }} />
          </div>
          <p className="text-sm font-semibold text-ink-secondary">Nạp lại ngày {day(c.resetsAt)}</p>
        </section>
      ))}
      <section aria-label="Lượt mua thêm" className={card}>
        <h2 className="text-lg font-black text-ink">Lượt mua thêm: {pool}</h2>
        <p className="text-sm font-semibold text-ink-secondary">Lượt mua thêm không reset theo tuần và không hết hạn.</p>
      </section>
      <div className="flex flex-wrap gap-3">
        <Link to="/vi-luot/mua-them" className={pillPrimary}>Mua thêm lượt</Link>
        <Link to="/vi-luot/lich-su" className={pillNeutral}>Xem lịch sử</Link>
      </div>
    </div>
  )
}
