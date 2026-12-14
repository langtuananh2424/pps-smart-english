import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import cam from '../../assets/exercises/cam-kinh-lup.webp'
import { chip, chipTone } from '../lectures/ui'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { fetchPlacementPreview } from './api'
import { startFailure } from './errors'
import { SKILL_LABEL } from './labels'
import { panelCard } from './Shell'

interface Props {
  isGuest: boolean
  resume: boolean
  retake: boolean // đã có kết quả cũ: nút đổi thành "Làm lại"
  starting: boolean
  error: string | null
  onStart: () => void
  onResume: () => void
}

export function PlacementUnavailable() {
  return (
    <section role="alert" className={panelCard}>
      <h1 className="text-2xl font-black text-ink">Chưa có đề kiểm tra</h1>
      <p className="font-semibold text-ink-secondary">Đề kiểm tra đầu vào chưa được mở. Bạn vui lòng quay lại sau.</p>
      <Link to="/khoa-hoc" className={pillNeutral}>Xem các khóa học</Link>
    </section>
  )
}

const timeLabel = (sec: number) => sec % 60 === 0 ? `${sec / 60} phút` : `${sec} giây`

export function Intro({ isGuest, resume, retake, starting, error, onStart, onResume }: Props) {
  const preview = useQuery({
    queryKey: ['placement', 'preview'],
    queryFn: ({ signal }) => fetchPlacementPreview(signal),
    // Đề đang xuất bản có thể khác đề của lượt còn dở.
    enabled: !resume,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    retry: false,
  })
  if (!resume && preview.isError && startFailure(preview.error) === 'unavailable') return <PlacementUnavailable />

  const data = !resume && preview.isSuccess ? preview.data : undefined
  const skills = Object.entries(SKILL_LABEL)
    .filter(([skill]) => !data || (data.questionsBySkill[skill] ?? 0) > 0)
    .map(([, label]) => label).join(' · ')

  return (
    <section className={panelCard}>
      <img src={cam} alt="" width={96} height={96} />
      <h1 className="text-2xl font-black leading-[30px] text-ink">Kiểm tra đầu vào</h1>
      <p className="font-semibold text-ink-secondary">Làm bài ngắn để biết band hiện tại và nhận gợi ý khóa học phù hợp.</p>
      <ul className="flex flex-wrap justify-center gap-2">
        {skills && <li className={`${chip} ${chipTone.plain}`}>{skills}</li>}
        {data && <li className={`${chip} ${chipTone.plain}`}>{data.questionCount} câu</li>}
        <li className={`${chip} ${chipTone.plain}`}>{data ? timeLabel(data.timeLimitSec) : 'Có giới hạn thời gian'}</li>
        <li className={`${chip} ${chipTone.plain}`}>Không tạm dừng được</li>
      </ul>
      {isGuest && <p className="text-sm font-semibold text-ink-secondary">Bạn làm được mà không cần đăng nhập, nhưng cần đăng ký hoặc đăng nhập để xem kết quả.</p>}
      {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
      <div className="mt-2 flex flex-wrap justify-center gap-3">
        {resume ? (
          <button type="button" onClick={onResume} className={pillPrimary}>Tiếp tục bài đang làm</button>
        ) : (
          <button type="button" onClick={onStart} disabled={starting} className={pillPrimary}>
            {starting ? 'Đang bắt đầu…' : retake ? 'Làm lại' : 'Bắt đầu'}
          </button>
        )}
        <Link to="/khoa-hoc" className={pillNeutral}>Để sau</Link>
      </div>
    </section>
  )
}
