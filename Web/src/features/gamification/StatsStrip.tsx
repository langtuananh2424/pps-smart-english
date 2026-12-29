import { Link } from 'react-router'
import flame from '../../assets/icons/flame.svg'
import star from '../../assets/icons/star.svg'
import { Icon } from '../../components/Icon'
import { useMeStats } from '../home/api'
import { formatXp } from '../home/format'

const pill = 'inline-flex min-h-12 md:min-h-9 items-center gap-1 rounded-full border-[1.5px] px-3 text-sm font-black tabular-nums transition-colors'

// HV-GAME-02, 04: chuỗi ngày và XP luôn trong tầm mắt ở mọi màn học viên (trang chủ đã có thanh riêng).
// Lỗi hoặc đang tải thì không hiện gì: thanh này chỉ để nhắc, không chặn nội dung trang.
export function StatsStrip() {
  const { data } = useMeStats()
  if (!data) return null
  const streakLabel = data.activeToday
    ? `Chuỗi ${data.streakCurrent} ngày, hôm nay đã học`
    : `Chuỗi ${data.streakCurrent} ngày, hôm nay chưa học`
  return (
    <div className="mb-3 flex justify-end gap-2 md:mb-4">
      <Link
        to="/chuoi-hoc"
        aria-label={streakLabel}
        title={streakLabel}
        className={`${pill} ${data.activeToday ? 'border-line bg-surface text-ink' : 'border-dashed border-line text-ink-secondary'} hover:bg-subtle`}
      >
        <Icon src={flame} size={16} className={data.activeToday ? 'text-brand' : 'text-ink-muted'} />
        {data.streakCurrent}
      </Link>
      <Link
        to="/ho-so"
        aria-label={`${data.title}, ${formatXp(data.xp)}`}
        title={data.title}
        className={`${pill} border-transparent bg-reward-bg text-reward-fg hover:border-line`}
      >
        <Icon src={star} size={14} className="text-reward-star" />
        {formatXp(data.xp)}
      </Link>
    </div>
  )
}
