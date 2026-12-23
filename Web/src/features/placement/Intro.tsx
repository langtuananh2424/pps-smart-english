import { Link } from 'react-router'
import cam from '../../assets/exercises/cam-kinh-lup.webp'
import { chip, chipTone } from '../lectures/ui'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { SKILL_LABEL } from './labels'
import { panelCard } from './Shell'
import type { PlacementTest } from './types'

interface Props {
  isGuest: boolean
  test: PlacementTest
  retake: boolean // đã có kết quả cũ: nút đổi thành "Làm lại"
  starting: boolean
  error: string | null
  onStart: () => void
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

export const timeLabel = (sec: number) => sec % 60 === 0 ? `${sec / 60} phút` : `${sec} giây`

export function Intro({ isGuest, test, retake, starting, error, onStart }: Props) {
  const skills = Object.entries(SKILL_LABEL)
    .filter(([skill]) => (test.questionsBySkill[skill] ?? 0) > 0)
    .map(([, label]) => label).join(' · ')

  return (
    <section className={panelCard}>
      <img src={cam} alt="" width={96} height={96} />
      <h1 className="w-full break-words text-2xl font-black leading-[30px] text-ink">{test.title}</h1>
      <p className="font-semibold text-ink-secondary">{test.kind === 'IELTS' ? 'Làm bài ngắn để biết band hiện tại và nhận gợi ý khóa học phù hợp.' : 'Làm bài để kiểm tra kiến thức hiện tại.'}</p>
      <ul className="flex flex-wrap justify-center gap-2">
        {skills && <li className={`${chip} ${chipTone.plain}`}>{skills}</li>}
        <li className={`${chip} ${chipTone.plain}`}>{test.questionCount} câu</li>
        <li className={`${chip} ${chipTone.plain}`}>{timeLabel(test.timeLimitSec)}</li>
        <li className={`${chip} ${chipTone.plain}`}>Không tạm dừng được</li>
      </ul>
      {isGuest && <p className="text-sm font-semibold text-ink-secondary">Bạn làm được mà không cần đăng nhập, nhưng cần đăng ký hoặc đăng nhập để xem kết quả.</p>}
      {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
      <div className="mt-2 flex flex-wrap justify-center gap-3">
        <button type="button" onClick={onStart} disabled={starting} className={pillPrimary}>
          {starting ? 'Đang bắt đầu…' : retake ? 'Làm lại' : 'Bắt đầu'}
        </button>
        <Link to="/khoa-hoc" className={pillNeutral}>Để sau</Link>
      </div>
    </section>
  )
}
