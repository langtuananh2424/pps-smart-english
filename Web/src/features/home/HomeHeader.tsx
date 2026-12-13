import flame from '../../assets/icons/flame.svg'
import star from '../../assets/icons/star.svg'
import { Icon } from '../../components/Icon'
import { NotificationBell } from '../notifications/NotificationBell'
import { useMeStats } from './api'
import { BlockError } from './BlockState'
import { formatXp } from './format'

const chip = 'inline-flex min-h-10 items-center gap-1 rounded-full border-2 border-line px-3 font-black lg:min-h-[46px] lg:px-4 lg:font-extrabold lg:text-base'

export function HomeHeader({ name }: { name: string }) {
  const stats = useMeStats()
  return (
    <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
      <div>
        <h1 className="text-2xl font-black leading-[30px] text-ink">Xin chào, {name}!</h1>
        <p className="font-semibold text-ink-secondary">Cùng chinh phục tiếng Anh mỗi ngày nhé.</p>
      </div>
      <div className="flex items-center gap-2 lg:gap-[10px]">
        {stats.data ? (
          <>
            <span className={`${chip} bg-surface text-ink shadow-edge-card`}>
              <Icon src={flame} size={18} className="text-brand" />
              {stats.data.streakCurrent}
              <span className="max-sm:sr-only">&nbsp;ngày</span>
            </span>
            {/* HV-GAME-02, 04: danh hiệu đi liền số XP để học viên thấy mình đang ở hạng nào */}
            <span className={`${chip} border-transparent bg-reward-bg text-reward-fg lg:border-line`}>
              <Icon src={star} size={16} className="text-reward-star" />
              <span className="max-[379px]:sr-only">{stats.data.title}</span>
              <span aria-hidden="true" className="mx-0.5 h-4 w-px bg-reward-fg/30 max-[379px]:hidden" />
              <span>{formatXp(stats.data.xp)}</span>
            </span>
          </>
        ) : stats.isError ? (
          <BlockError onRetry={() => stats.refetch()} />
        ) : (
          <span aria-hidden="true" className="h-10 w-40 animate-pulse rounded-full bg-muted" />
        )}
        <NotificationBell />
      </div>
    </header>
  )
}
