import { Link } from 'react-router'
import { Icon } from '../../components/Icon'
import { BlockError, Skeleton } from '../home/BlockState'
import { badgeIcon, progressLabel, useBadges, type Badge } from './badgeData'

// Huy hiệu tròn dùng chung cho thẻ ở Hồ sơ và hộp chúc mừng. Chưa đạt: xám và mờ (HV-GAME-07).
export function BadgeMedal({ badge, size = 'md' }: { badge: Pick<Badge, 'metric' | 'earned'>; size?: 'md' | 'lg' }) {
  const box = size === 'lg' ? 'size-24' : 'size-14'
  return (
    <span
      aria-hidden="true"
      className={`grid shrink-0 place-items-center rounded-full border-2 ${box} ${
        badge.earned ? 'border-reward-star bg-reward-bg text-reward-fg shadow-[0_3px_0_#f59f00]' : 'border-line bg-muted text-ink-muted'
      }`}
    >
      <Icon src={badgeIcon(badge.metric)} size={size === 'lg' ? 44 : 26} />
    </span>
  )
}

function BadgeTile({ badge }: { badge: Badge }) {
  const pct = Math.round((Math.min(badge.progress, badge.threshold) / badge.threshold) * 100)
  return (
    <li className={`flex flex-col items-center gap-2 rounded-md border p-3 text-center ${badge.earned ? 'border-line bg-surface' : 'border-dashed border-line bg-page'}`}>
      <BadgeMedal badge={badge} />
      <p className={`text-sm font-black leading-5 ${badge.earned ? 'text-ink' : 'text-ink-secondary'}`}>{badge.name}</p>
      <p className="text-xs font-semibold leading-4 text-ink-secondary">{badge.description}</p>
      {badge.earned ? (
        <span className="mt-auto rounded-full bg-success-bg px-2 py-0.5 text-xs font-extrabold text-success-fg">Đã đạt</span>
      ) : (
        <div className="mt-auto flex w-full flex-col gap-1">
          <div
            role="progressbar"
            aria-label={`Tiến độ huy hiệu ${badge.name}`}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={pct}
            className="h-1.5 overflow-hidden rounded-full bg-muted"
          >
            <div className="h-full rounded-full bg-reward-star" style={{ width: `${pct}%` }} />
          </div>
          <span className="text-xs font-extrabold tabular-nums text-ink-secondary">{progressLabel(badge)}</span>
        </div>
      )}
    </li>
  )
}

// HV-GAME-07: bộ huy hiệu ở Hồ sơ, đã đạt lên trước, mỗi huy hiệu ghi cách đạt.
export function BadgesCard() {
  const q = useBadges()
  const list = q.data ? [...q.data.badges].sort((a, b) => Number(b.earned) - Number(a.earned)) : []
  return (
    <section aria-labelledby="badges-title" className="flex flex-col gap-3 rounded-[22px] border border-line bg-surface p-4 lg:rounded-lg lg:p-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="badges-title" className="text-xl font-black leading-[27px] text-ink">Huy hiệu</h2>
        {q.data && (
          <span className="text-sm font-extrabold tabular-nums text-ink-secondary">
            Đã đạt {q.data.earnedCount}/{q.data.badges.length}
          </span>
        )}
      </div>
      {q.isError ? (
        <BlockError onRetry={() => q.refetch()} />
      ) : !q.data ? (
        <Skeleton className="h-[180px] w-full" />
      ) : (
        <ul className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-4">
          {list.map((b) => <BadgeTile key={b.code} badge={b} />)}
        </ul>
      )}
      <Link
        to="/bang-xep-hang"
        className="flex h-12 items-center justify-center rounded-sm border border-line bg-surface px-4 text-[15px] font-extrabold text-brand-strong lg:self-start"
      >
        Xem bảng xếp hạng tuần
      </Link>
    </section>
  )
}
