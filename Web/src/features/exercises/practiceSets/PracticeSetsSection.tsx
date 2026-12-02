import { useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { BlockError, Skeleton } from '../../home/BlockState'
import { btnNeutral, chip } from '../../lectures/ui'
import { startPracticeSet, usePracticeSets } from './api'
import { SetCover } from './SetCover'
import { PRACTICE_SKILLS, skillLabel } from './skills'
import type { PracticeSetCard } from './types'

function SetCardView({ s, courseId, slug }: { s: PracticeSetCard; courseId: number; slug?: string }) {
  const navigate = useNavigate()
  const qc = useQueryClient()
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState('')
  const open = s.my.openAttemptId != null
  const go = async () => {
    setErr('')
    setBusy(true)
    try {
      // Lượt dở: màn làm bài tự tìm lượt đang mở; lượt mới thì tạo trước rồi mới vào.
      if (!open) {
        await startPracticeSet(s.id, courseId)
        void qc.invalidateQueries({ queryKey: ['me', 'practice-sets', courseId] })
      }
      navigate(`/bai-tap/${s.id}`)
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Không bắt đầu được, vui lòng thử lại.')
    } finally {
      setBusy(false)
    }
  }
  const status = s.my.attempts === 0 ? 'Chưa làm' : `Đã làm ${s.my.attempts} lần${s.my.bestPercent != null ? ` · đúng ${Math.round(s.my.bestPercent)}%` : ''}`
  return (
    <li className="flex flex-col gap-3 rounded-[20px] border-[1.5px] border-line bg-surface p-4 shadow-edge-card">
      <SetCover skill={s.skill} url={s.thumbnailUrl} />
      <div className="flex flex-wrap gap-1.5">
        <span className={`${chip} bg-brand-soft font-black text-brand-strong`}>{skillLabel(s.skill)}</span>
        {s.mode === 'EXAM' && <span className={`${chip} bg-muted font-black text-ink-secondary`}>Thi thử</span>}
        {s.isTrial && <span className={`${chip} bg-success-bg font-black text-success-fg`}>Học thử</span>}
      </div>
      <h3 className="text-lg font-black text-ink">{s.title}</h3>
      {s.description && <p className="line-clamp-2 text-sm font-semibold leading-5 text-ink-secondary">{s.description}</p>}
      <p className="text-sm font-extrabold text-ink-secondary">
        {s.questionCount} câu{s.timeLimitSec ? ` · ${Math.ceil(s.timeLimitSec / 60)} phút` : ''}
      </p>
      <p className="text-xs font-extrabold text-ink-secondary">{status}</p>
      {s.locked ? (
        <Link to={`/khoa-hoc/${slug ?? ''}`} className={`${btnNeutral} mt-auto`}>
          Trả phí · Mở khóa
        </Link>
      ) : (
        <button type="button" onClick={() => void go()} disabled={busy} className={`${btnNeutral} mt-auto disabled:opacity-60`}>
          {open ? 'Làm tiếp' : s.my.attempts > 0 ? 'Làm lại' : 'Bắt đầu'}
        </button>
      )}
      {err && (
        <p role="alert" className="text-sm font-bold text-danger-fg">
          {err}
        </p>
      )}
    </li>
  )
}

const tab = (on: boolean) =>
  `min-h-11 rounded-full border px-4 text-sm font-extrabold ${on ? 'border-brand bg-subtle text-ink' : 'border-line bg-surface text-ink-secondary'}`

// Khối "Đề luyện tập" của trang Luyện tập (đề do CMS biên soạn riêng, độc lập bài tập bài giảng).
export function PracticeSetsSection({ courseId, slug }: { courseId: number; slug?: string }) {
  const q = usePracticeSets(courseId)
  const [skill, setSkill] = useState('')
  const [topic, setTopic] = useState('')
  const sets = q.data ?? []
  const topics = useMemo(() => [...new Map(sets.flatMap((s) => s.topics).map((t) => [t.id, t])).values()], [sets])
  // Đề không gắn chủ đề nào là đề dùng chung nên luôn hiện (khớp topicId của backend).
  const shown = sets.filter((s) => (!skill || s.skill === skill) && (!topic || !s.topics.length || s.topics.some((t) => String(t.id) === topic)))

  return (
    <section aria-label="Đề luyện tập" className="flex flex-col gap-3">
      <h2 className="text-xl font-black text-ink">Đề luyện tập</h2>
      {q.isPending && <Skeleton className="h-44" />}
      {q.isError && <BlockError onRetry={() => q.refetch()} />}
      {q.isSuccess && sets.length === 0 && <p className="font-bold text-ink-secondary">Chưa có đề luyện tập cho khóa này.</p>}
      {sets.length > 0 && (
        <>
          <div className="flex flex-wrap items-center gap-2">
            <button type="button" aria-pressed={!skill} className={tab(!skill)} onClick={() => setSkill('')}>
              Tất cả
            </button>
            {PRACTICE_SKILLS.filter(([k]) => sets.some((s) => s.skill === k)).map(([k, label]) => (
              <button key={k} type="button" aria-pressed={skill === k} className={tab(skill === k)} onClick={() => setSkill(k)}>
                {label}
              </button>
            ))}
            {topics.length > 0 && (
              <label className="ml-auto flex items-center gap-2 text-sm font-extrabold text-ink">
                Chủ đề
                <select value={topic} onChange={(e) => setTopic(e.target.value)} className="min-h-11 rounded-sm border border-line-input bg-input px-3 font-semibold">
                  <option value="">Tất cả</option>
                  {topics.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.title}
                    </option>
                  ))}
                </select>
              </label>
            )}
          </div>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {shown.map((s) => (
              <SetCardView key={s.id} s={s} courseId={courseId} slug={slug} />
            ))}
          </ul>
        </>
      )}
    </section>
  )
}
