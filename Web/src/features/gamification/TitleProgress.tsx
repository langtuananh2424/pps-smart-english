import star from '../../assets/icons/star.svg'
import { Icon } from '../../components/Icon'
import { BlockError, Skeleton } from '../home/BlockState'
import { useMeStats } from '../home/api'
import { formatXp } from '../home/format'
import type { MeStats } from '../home/types'
import { titleProgress } from './level'

// Huy hiệu danh hiệu (Tập sự, Tự tin, Chuyên gia) dùng chung cho thanh đầu, thẻ và màn kết quả.
export function TitleBadge({ title, className = '' }: { title: string; className?: string }) {
  return (
    <span className={`inline-flex items-center gap-1 rounded-full bg-reward-bg px-2.5 py-0.5 text-sm font-black text-reward-fg ${className}`}>
      <Icon src={star} size={14} className="text-reward-star" />
      {title}
    </span>
  )
}

// HV-GAME-02: danh hiệu hiện tại, thanh tiến độ và số XP còn thiếu tới danh hiệu kế.
export function TitleProgressView({ stats }: { stats: MeStats }) {
  const p = titleProgress(stats)
  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <TitleBadge title={p.title} />
        {/* Tổng XP đã có ở thanh đầu và thẻ chuỗi; ở đây chỉ nói quãng tới mốc kế */}
        {stats.nextTitleXp != null && (
          <span className="text-sm font-extrabold text-ink-secondary tabular-nums">
            {stats.xp.toLocaleString('vi-VN')} / {formatXp(stats.nextTitleXp)}
          </span>
        )}
      </div>
      <div
        role="progressbar"
        aria-label={p.nextTitle ? `Tiến độ tới danh hiệu ${p.nextTitle}` : 'Đã đạt danh hiệu cao nhất'}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={p.pct}
        className="h-2.5 overflow-hidden rounded-full bg-muted"
      >
        <div className="h-full rounded-full bg-reward-star transition-[width] duration-500 ease-out" style={{ width: `${p.pct}%` }} />
      </div>
      <p className="text-sm font-semibold text-ink-secondary">
        {p.nextTitle
          ? <>Còn <strong className="font-black text-ink tabular-nums">{p.remaining.toLocaleString('vi-VN')} XP</strong> nữa lên {p.nextTitle}</>
          : 'Bạn đã đạt danh hiệu cao nhất. Giữ phong độ nhé!'}
      </p>
    </div>
  )
}

// Thẻ danh hiệu ở Trang chủ: nằm cột phải trên desktop (HV-GAME-17), xếp dưới tiến độ tuần trên mobile.
export function TitleCard() {
  const stats = useMeStats()
  return (
    <section aria-labelledby="title-card-heading" className="flex flex-col gap-3 rounded-lg border border-line-subtle bg-surface px-4 py-[18px] shadow-edge-card lg:px-6">
      <h2 id="title-card-heading" className="text-base font-black text-ink lg:text-lg lg:leading-6">Danh hiệu học tập</h2>
      {stats.data ? <TitleProgressView stats={stats.data} /> : stats.isError ? <BlockError onRetry={() => stats.refetch()} /> : <Skeleton className="h-[74px] w-full" />}
    </section>
  )
}
