import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { btnNeutral, chip } from '../../lectures/ui'
import { fetchForcedParts } from '../../practice/api'
import { selectForcedQueue } from '../../practice/listening/useForcedQueue'
import { useFromHere } from '../../practice/useBackTo'
import { startPracticeSet } from './api'
import { SetCover } from './SetCover'
import { skillLabel } from './skills'
import type { PracticeSetCard } from './types'

export function SetCardView({ s, courseId, slug }: { s: PracticeSetCard; courseId: number; slug?: string }) {
  const navigate = useNavigate()
  const here = useFromHere()
  const qc = useQueryClient()
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState('')
  const open = s.my.openAttemptId != null
  const go = async () => {
    setErr('')
    setBusy(true)
    try {
      let forcedQueue: number[] = []
      // Lượt dở: màn làm bài tự tìm lượt đang mở; lượt mới thì tạo trước rồi mới vào.
      if (!open) {
        if (s.mode === 'PRACTICE' && (s.skill === 'LISTENING' || s.skill === 'READING')) {
          const status = await fetchForcedParts(s.id)
          forcedQueue = selectForcedQueue(status, status.allDone === true)
        }
        await startPracticeSet(s.id, courseId, forcedQueue.length ? [forcedQueue[0]] : undefined)
        void qc.invalidateQueries({ queryKey: ['me', 'practice-sets', courseId] })
      }
      navigate(`/bai-tap/${s.id}`, { state: forcedQueue.length ? { ...here, forcedQueue } : here })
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
