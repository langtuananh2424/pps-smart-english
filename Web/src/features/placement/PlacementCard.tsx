import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import cam from '../../assets/exercises/cam-kinh-lup.webp'
import { formatBand } from '../courses/format'
import { useMyPlacement, usePlacementTests } from './api'
import { levelLabel } from './labels'

// Lối vào kiểm tra đầu vào ở trang Khóa học (FR-TEST-01, FR-GOAL-03), cho cả khách. Chưa có đề xuất bản thì ẩn;
// lỗi khác (kể cả hết lượt xem theo IP) vẫn hiện vì học viên vẫn vào làm được.
export function PlacementCard() {
  const { user, loading } = useAuth()
  const mine = useMyPlacement(!!user)
  const checking = loading || (!!user && mine.isPending)
  const newest = user ? mine.data?.result : null
  // D-269: lượt thiếu kỹ năng không có điểm chung thì vẫn nêu band tổng đã có.
  const result = newest?.partial ? mine.data?.results.find((r) => !r.partial) ?? newest : newest
  const tests = usePlacementTests(!checking && !result)

  if (checking || (!result && (tests.isPending || tests.data?.length === 0))) return null
  const note = result
    ? result.overallBand != null ? `Band hiện tại của bạn: ${formatBand(result.overallBand)}`
      : result.overallLevel != null ? `Trình độ hiện tại của bạn: ${levelLabel(result.overallLevel)}` : `Bài gần nhất: ${result.testTitle}`
    : tests.data ? `${tests.data.length} đề` : 'Kiểm tra trình độ hiện tại'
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
