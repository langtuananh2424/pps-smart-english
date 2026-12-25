import { useEffect, useState, type CSSProperties } from 'react'
import { Link } from 'react-router'
import { CamMascot } from '../gamification/cam/CamMascot'
import { allowsMotion } from '../practice/QuestionFeedback'
import { useMyCourses } from '../home/api'
import { formatBand } from '../courses/format'
import { percent } from '../exercises/format'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { formatScore } from '../practice/ResultView'
import { levelLabel, SKILL_LABEL } from './labels'
import type { PlacementResult } from './types'
import { useCountUp } from './useCountUp'

const TITLE = 'Bạn đã hoàn thành bài kiểm tra!'
const STEP_MS = 60

// Khối khóa tách riêng để khách không gọi API khóa của tôi (D-262).
function CourseSuggestion({ course, cefr, scoreLabel, className, style }: { course: PlacementResult['recommendedCourse']; cefr: boolean; scoreLabel: string; className: string; style?: CSSProperties }) {
  // Đã có khóa này ở trạng thái ACTIVE thì vào học, không bán lại; TRIAL/EXPIRED giữ nút mua.
  const owned = useMyCourses().data?.some((c) => c.courseId === course?.courseId && c.status === 'ACTIVE')
  return (
    <div style={style} className={`flex flex-col gap-3 rounded-lg border border-line-brand bg-surface p-5 ${className}`}>
      <p className="text-[13px] font-extrabold text-brand-strong">KHÓA GỢI Ý</p>
      {course ? (
        <>
          <h2 className="text-xl font-black leading-6 text-ink">{course.title}</h2>
          <p className="text-sm font-semibold text-ink-secondary">Phù hợp với {scoreLabel} của bạn.</p>
          <div className="flex flex-wrap gap-3">
            {owned ? (
              <Link to={`/bai-giang/khoa/${course.courseId}`} className={pillPrimary}>Vào học</Link>
            ) : (
              <Link to={`/thanh-toan?khoa=${course.slug}`} className={pillPrimary}>Mua gói học</Link>
            )}
            <Link to="/khoa-hoc" className={pillNeutral}>Xem các khóa</Link>
          </div>
        </>
      ) : (
        <>
          <p className="font-semibold text-ink-secondary">{cefr ? 'Chưa có khóa gợi ý cho' : 'Chưa có khóa nào khớp'} {scoreLabel}. Hãy xem toàn bộ khóa học.</p>
          <Link to="/khoa-hoc" className={`${pillNeutral} self-start`}>Xem các khóa</Link>
        </>
      )}
    </div>
  )
}

// D-90: band tổng, từng kỹ năng (đúng/tổng, %, band) và khóa gợi ý; không hiện đáp án từng câu.
// celebrate: vừa nộp xong thì bắn pháo giấy; xem lại kết quả cũ thì không.
export function ResultCard({ result, notice, celebrate = false, guest = false }: { result: PlacementResult; notice?: string; celebrate?: boolean; guest?: boolean }) {
  const [lively] = useState(allowsMotion)
  const band = useCountUp(result.overallBand ?? 0, lively)
  const scores = Object.values(result.skills)
  const correct = scores.reduce((sum, s) => sum + s.correct, 0)
  const total = scores.reduce((sum, s) => sum + s.total, 0)
  const riseClass = lively ? 'animate-xp-rise' : ''
  const delay = (ms: number) => (lively ? { animationDelay: `${ms}ms` } : undefined)
  useEffect(() => {
    if (!celebrate || !lively) return
    void import('canvas-confetti').then(({ default: confetti }) => {
      void confetti({ particleCount: 70, spread: 75, origin: { y: 0.4 }, disableForReducedMotion: true })
    }).catch(() => {})
  }, [celebrate, lively])
  const level = result.overallLevel == null ? null : levelLabel(result.overallLevel)
  const scoreLabel = result.overallBand != null ? `band ${formatBand(result.overallBand)}` : level != null ? `trình độ ${level}` : null
  return (
    <section aria-label="Kết quả kiểm tra đầu vào" className="mx-auto flex w-full max-w-2xl flex-col gap-4">
      {notice && <p role="status" className="rounded-md bg-subtle px-4 py-3 text-sm font-bold text-brand-ink">{notice}</p>}
      <div className="flex flex-col items-center gap-4 rounded-lg border border-line-subtle bg-surface p-6 text-center shadow-edge-card sm:flex-row sm:gap-8 sm:p-8 sm:text-left">
        <div className={`size-36 shrink-0 sm:size-44 ${lively ? 'animate-cam-float' : ''}`}>
          <CamMascot mood="celebrate" />
        </div>
        <div className="flex min-w-0 flex-1 flex-col items-center gap-3 sm:items-start">
          <h1 aria-label={TITLE} className="text-2xl font-black leading-[30px] text-ink [text-wrap:balance] sm:text-[28px] sm:leading-9">
            {TITLE.split(' ').map((word, i) => (
              <span key={i} aria-hidden="true">
                <span style={delay(i * STEP_MS)} className={`inline-block ${riseClass}`}>{word}</span>{' '}
              </span>
            ))}
          </h1>
          <p className="w-full break-words font-extrabold text-ink">{result.testTitle}</p>
          {result.overallBand != null ? (
            <div className="flex items-baseline gap-3">
              <p aria-label="Band tổng" className="text-6xl font-black leading-[1.1] tabular-nums text-brand-strong">{formatBand(band)}</p>
              <p className="font-extrabold text-ink-secondary">Band tổng</p>
            </div>
          ) : level != null ? (
            <div className="flex flex-wrap items-baseline justify-center gap-x-3 sm:justify-start">
              <p aria-label="Trình độ CEFR" className="text-5xl font-black leading-[1.1] text-brand-strong sm:text-6xl">{level}</p>
              <p className="font-extrabold text-ink-secondary">Trình độ CEFR</p>
            </div>
          ) : (
            <>
              <p className="text-4xl font-black text-brand-strong">Đúng {formatScore(correct)}/{total} câu</p>
              <p className="font-semibold text-ink-secondary">Trình độ CEFR sẽ được bổ sung sau.</p>
            </>
          )}
          <p className="font-semibold text-ink-secondary">{guest ? 'Đây là kết quả bài làm của bạn.' : 'Đây là điểm xuất phát của bạn. Cam sẽ học cùng bạn từ đây!'}</p>
        </div>
      </div>
      <ul className="grid gap-3 sm:grid-cols-[repeat(auto-fit,minmax(180px,1fr))]">
        {Object.entries(result.skills).map(([skill, s], i) => (
          <li key={skill} style={delay(500 + i * 120)} className={`flex flex-col gap-1 rounded-lg border border-line bg-surface p-4 ${riseClass}`}>
            <span className="font-black text-ink">{SKILL_LABEL[skill] ?? skill}</span>
            {result.overallBand != null && s.band != null && <span className="text-3xl font-black text-brand-strong">Band {formatBand(s.band)}</span>}
            {level != null && s.level != null && <span className="text-3xl font-black text-brand-strong">{levelLabel(s.level)}</span>}
            <span aria-hidden="true" className="my-1 h-2.5 overflow-hidden rounded-full bg-muted">
              <span style={{ width: `${s.percent}%`, ...delay(700 + i * 120) }} className={`block h-full origin-left rounded-full bg-brand ${lively ? 'animate-bar-grow' : ''}`} />
            </span>
            <span className="text-sm font-semibold text-ink-secondary">
              Đúng {formatScore(s.correct)}/{s.total} câu · {percent(s.percent)}
            </span>
          </li>
        ))}
      </ul>
      {scoreLabel != null && !guest && (
        <CourseSuggestion course={result.recommendedCourse} cefr={level != null} scoreLabel={scoreLabel} className={riseClass} style={delay(900)} />
      )}
    </section>
  )
}
