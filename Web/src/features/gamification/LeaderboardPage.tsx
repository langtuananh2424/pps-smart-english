import { useState } from 'react'
import { Link } from 'react-router'
import { BlockError, Skeleton } from '../home/BlockState'
import { formatXp } from '../home/format'
import { useLeaderboard, useLeaderboardVisibility, type Leaderboard, type LeaderboardEntry } from './leaderboard'

const dayMonth = (iso: string) => {
  const [, m, d] = iso.split('-')
  return `${d}/${m}`
}

function Row({ e }: { e: LeaderboardEntry }) {
  const top = e.rank <= 3
  return (
    <li
      aria-current={e.me ? 'true' : undefined}
      className={`flex items-center gap-3 rounded-md border px-3 py-2.5 ${e.me ? 'border-brand bg-subtle' : 'border-line bg-surface'}`}
    >
      <span
        className={`grid size-9 shrink-0 place-items-center rounded-full text-sm font-black tabular-nums ${
          top ? 'bg-reward-bg text-reward-fg' : 'bg-muted text-ink-secondary'
        }`}
      >
        {e.rank}
      </span>
      <span className="flex min-w-0 flex-1 flex-col">
        <span className="truncate text-base font-extrabold text-ink">
          {e.name}
          {e.me && <span className="font-bold text-brand-strong"> (bạn)</span>}
        </span>
        {e.title && <span className="text-xs font-bold text-ink-secondary">{e.title}</span>}
      </span>
      <span className="shrink-0 text-base font-black tabular-nums text-brand-strong">{formatXp(e.weekXp)}</span>
    </li>
  )
}

// Hạng của mình khi không lọt top: vẫn cho biết mình đang ở đâu.
function MyStanding({ me, inList }: { me: Leaderboard['me']; inList: boolean }) {
  if (inList) return null
  return (
    <p className="rounded-md border border-dashed border-line bg-page px-3 py-2.5 text-[15px] font-bold text-ink-secondary">
      {me.rank == null
        ? 'Bạn chưa có XP tuần này. Học một bài để vào bảng nhé.'
        : `Bạn đang đứng hạng ${me.rank} với ${formatXp(me.weekXp)}.`}
    </p>
  )
}

function VisibilitySwitch({ hidden }: { hidden: boolean }) {
  const toggle = useLeaderboardVisibility()
  return (
    <div className="flex flex-col gap-1">
      <button
        type="button"
        role="switch"
        aria-checked={hidden}
        disabled={toggle.isPending}
        onClick={() => toggle.mutate(!hidden)}
        className="flex w-full items-center justify-between gap-3 rounded-sm border border-line bg-page px-3.5 py-2.5 text-left text-sm font-bold text-ink transition-colors hover:border-brand/40 disabled:opacity-60"
      >
        <span>Ẩn tên tôi trên bảng xếp hạng</span>
        <span className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors ${hidden ? 'bg-brand' : 'bg-line'}`}>
          <span className={`inline-block size-4 rounded-full bg-white shadow transition-transform ${hidden ? 'translate-x-6' : 'translate-x-1'}`} />
        </span>
      </button>
      <p className="text-xs font-semibold text-ink-secondary">
        Khi ẩn, người khác thấy bạn là "Học viên ẩn danh". Bảng chỉ tính XP, không hiện điểm thi.
      </p>
      {toggle.isError && <p role="alert" className="text-xs font-bold text-danger">Chưa lưu được, bạn thử lại nhé.</p>}
    </div>
  )
}

// HV-GAME-08, HV-RET-08: bảng xếp hạng XP tuần (thứ Hai đến Chủ nhật), toàn hệ thống hoặc trong lớp đang học.
export function LeaderboardPage() {
  const [classId, setClassId] = useState<number | null>(null)
  const q = useLeaderboard(classId)
  const all = useLeaderboard(null) // danh sách lớp lấy từ lần đọc toàn hệ thống, dùng chung cache
  const classes = all.data?.classes ?? []
  const d = q.data
  const tabs = [{ id: null as number | null, name: 'Toàn hệ thống' }, ...classes]
  return (
    <div className="flex flex-col gap-4">
      <h1 className="text-[27px] font-black leading-[37px] text-ink lg:text-4xl lg:leading-[50px]">Bảng xếp hạng tuần</h1>
      <p className="text-[15px] font-semibold text-ink-secondary">
        {d ? `Tính XP từ ${dayMonth(d.weekStart)} đến ${dayMonth(d.weekEnd)}. ` : ''}Bảng làm mới vào thứ Hai hằng tuần.
      </p>
      {classes.length > 0 && (
        <div role="group" aria-label="Phạm vi xếp hạng" className="flex flex-wrap gap-2">
          {tabs.map((t) => (
            <button
              key={t.id ?? 'all'}
              type="button"
              aria-pressed={classId === t.id}
              onClick={() => setClassId(t.id)}
              className={`h-12 rounded-full border md:h-10 px-4 text-sm font-extrabold ${
                classId === t.id ? 'border-brand-strong bg-brand-strong text-white' : 'border-line bg-surface text-ink'
              }`}
            >
              {t.name}
            </button>
          ))}
        </div>
      )}
      {q.isError ? (
        <BlockError onRetry={() => q.refetch()} />
      ) : !d ? (
        <Skeleton className="h-[320px] w-full rounded-lg" />
      ) : (
        <section aria-label="Danh sách xếp hạng" className="flex flex-col gap-2">
          {d.entries.length === 0 ? (
            <p className="rounded-md bg-subtle p-4 text-[15px] font-bold text-ink-secondary">Tuần này chưa ai có XP. Bạn mở màn trước nhé!</p>
          ) : (
            <ol className="flex flex-col gap-2">
              {d.entries.map((e, i) => <Row key={`${e.rank}-${i}`} e={e} />)}
            </ol>
          )}
          <MyStanding me={d.me} inList={d.entries.some((e) => e.me)} />
          <VisibilitySwitch hidden={d.me.hidden} />
        </section>
      )}
      <div className="flex flex-col gap-2 sm:flex-row">
        <Link to="/ho-so" className="flex h-12 items-center justify-center rounded-sm border border-line bg-surface px-4 text-[15px] font-extrabold text-brand-strong max-sm:w-full">
          Về hồ sơ
        </Link>
      </div>
    </div>
  )
}
