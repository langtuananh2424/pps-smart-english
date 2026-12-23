import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import cam from '../../assets/exercises/cam-kinh-lup.webp'
import { formatBand } from '../courses/format'
import { useMyPlacement, usePlacementPreview } from './api'
import { startFailure } from './errors'
import { timeLabel } from './Intro'

// Lối vào kiểm tra đầu vào ở trang Khóa học (FR-TEST-01, FR-GOAL-03), cho cả khách. Chưa có đề xuất bản thì ẩn;
// lỗi khác (kể cả hết lượt xem theo IP) vẫn hiện vì học viên vẫn vào làm được.
export function PlacementCard() {
  const { user, loading } = useAuth()
  const mine = useMyPlacement(!!user)
  const checking = loading || (!!user && mine.isPending)
  const result = user ? mine.data : null
  const preview = usePlacementPreview(!checking && !result)

  if (checking || (!result && (preview.isPending || (preview.isError && startFailure(preview.error) === 'unavailable')))) return null
  const note = result
    ? `Band hiện tại của bạn: ${formatBand(result.overallBand)}`
    : ['Biết band hiện tại và khóa phù hợp', ...(preview.data ? [`${preview.data.questionCount} câu`, timeLabel(preview.data.timeLimitSec)] : [])].join(' · ')
  return (
    <Link to="/kiem-tra-dau-vao" className="flex flex-wrap items-center gap-x-4 gap-y-3 rounded-lg border border-line-brand bg-subtle p-4 shadow-edge-card">
      <img src={cam} alt="" width={56} height={56} className="shrink-0" />
      <span className="min-w-0 flex-1">
        <span className="block text-lg font-black leading-6 text-ink">{result ? 'Kiểm tra đầu vào' : 'Kiểm tra đầu vào miễn phí'}</span>
        <span className="block text-sm font-semibold text-ink-secondary">{note}</span>
      </span>
      <span className="flex min-h-11 w-full items-center justify-center rounded-md bg-brand px-5 text-base font-black text-white shadow-edge-primary sm:w-auto">
        {result ? 'Xem kết quả' : 'Làm bài'}
      </span>
    </Link>
  )
}
