import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { ApiError } from '../../lib/api'
import { fromItems } from '../practice/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { claimPlacement, fetchMine, isNetworkError, startPlacement, useMyPlacement, usePlacementTests } from './api'
import { inlineMessage, startFailure } from './errors'
import { GuestGate } from './GuestGate'
import { Picker } from './Picker'
import { ResultCard } from './ResultCard'
import { Session } from './Session'
import { panelCard, Shell } from './Shell'
import { clearLocal, clearUi, loadLocal, saveLocal } from './store'
import type { PlacementResult, Saved, Started, Submitted } from './types'

type Playable = Saved & { started: Started }
type View =
  | { k: 'intro' }
  | { k: 'play'; saved: Playable }
  | { k: 'gate' }
  | { k: 'busy' }
  | { k: 'claimError'; saved: Saved; text: string }
  | { k: 'result'; result: PlacementResult | null; notice?: string; retryTestId?: number }

const CLAIM_EXHAUSTED = 'Bạn đã hết lượt làm đề này nên bài vừa làm không được ghi nhận.'
const START_EXHAUSTED = 'Bạn đã hết lượt làm lại đề này.'

function exhaustedTestId(e: unknown) {
  if (e instanceof ApiError && e.details && typeof e.details === 'object' && 'testId' in e.details && typeof e.details.testId === 'number') return e.details.testId
}

// /kiem-tra-dau-vao (FR-TEST-01/02, FR-GOAL-03). Công khai: khách làm được, đăng ký/đăng nhập mới xem kết quả (D-39).
export function PlacementPage() {
  const { user, loading } = useAuth()
  const qc = useQueryClient()
  const [view, setView] = useState<View>({ k: 'intro' })
  const [local, setLocal] = useState(() => {
    const saved = loadLocal()
    return saved && !saved.submitted ? saved : null
  })
  const [starting, setStarting] = useState(false)
  const [failure, setFailure] = useState<{ text: string; search?: string } | null>(null)
  const booted = useRef(false)
  const mine = useMyPlacement(!!user)
  const [params, setParams] = useSearchParams()
  const tests = usePlacementTests(!loading && view.k === 'intro' && !local?.started)

  const showExhausted = useCallback(async (testId: number | undefined, notice: string) => {
    setView({ k: 'busy' })
    const mine = testId === undefined ? null : await fetchMine().catch(() => null)
    const result = mine?.results.find((r) => r.testId === testId) ?? null
    setView({ k: 'result', result, notice, retryTestId: result ? undefined : testId })
  }, [])

  // Kết quả đã chốt: dọn localStorage, làm mới các màn dùng band (trang chủ, thống kê bài tập, gợi ý khóa).
  const finish = useCallback((attemptId: number, result: PlacementResult) => {
    clearLocal(attemptId)
    setLocal(null)
    void qc.invalidateQueries({ queryKey: ['me'] })
    setView({ k: 'result', result })
  }, [qc])

  const claim = useCallback(async (s: Saved) => {
    setView({ k: 'busy' })
    try {
      finish(s.attemptId, await claimPlacement(s.attemptId, s.guestToken))
    } catch (e) {
      if (e instanceof ApiError && e.code === 'placement_retakes_exhausted') {
        clearLocal(s.attemptId)
        setLocal(null)
        await showExhausted(exhaustedTestId(e), CLAIM_EXHAUSTED)
      } else if (e instanceof ApiError && (e.status === 404 || e.status === 403)) {
        clearLocal(s.attemptId)
        setFailure({ text: 'Lượt làm bài này không còn hiệu lực (có thể đã quá hạn lưu). Bạn có thể làm bài mới.' })
        setView({ k: 'intro' })
      } else {
        setView({ k: 'claimError', saved: s, text: isNetworkError(e) ? 'Mất kết nối, kiểm tra mạng rồi thử lại.' : inlineMessage(e) })
      }
    }
  }, [finish, showExhausted])

  // Lượt đã nộp cần biết trạng thái đăng nhập để claim hoặc chờ đăng nhập.
  useEffect(() => {
    if (loading || booted.current) return
    booted.current = true
    const s = loadLocal()
    if (!s?.submitted) return
    if (user) void claim(s)
    else setView({ k: 'gate' })
  }, [loading, user, claim])

  const start = async (testId: number) => {
    setStarting(true)
    setFailure(null)
    try {
      const st = await startPlacement(testId)
      const prev = loadLocal()
      if (prev && prev.attemptId !== st.attemptId) clearLocal(prev.attemptId)
      // Cùng một lượt thì bản trên máy mới hơn nháp server (mỗi thay đổi lưu ngay).
      const saved: Playable = prev?.attemptId === st.attemptId && !prev.submitted && prev.started
        ? { ...prev, started: prev.started }
        : { attemptId: st.attemptId, guestToken: st.guestToken, submitted: false, started: st, answers: fromItems(st.draftAnswers), deadlineMs: Date.now() + st.remainingSec * 1000 }
      saveLocal(saved)
      setLocal(saved)
      setView({ k: 'play', saved })
    } catch (e) {
      const f = startFailure(e)
      if (f === 'exhausted') await showExhausted(exhaustedTestId(e), START_EXHAUSTED)
      else if (f === 'unavailable') {
        const kind = params.get('dang')
        setParams(kind ? { dang: kind } : {}, { replace: true })
        setFailure({ text: 'Đề này không còn được mở. Bạn vui lòng chọn đề khác.' })
        void tests.refetch()
      }
      else setFailure({ ...f, search: params.toString() })
    } finally {
      setStarting(false)
    }
  }

  const done = async (s: Saved, r: Submitted) => {
    if (r.result) return finish(s.attemptId, r.result)
    if (r.requiresLogin) {
      saveLocal({ attemptId: s.attemptId, guestToken: s.guestToken, submitted: true, answers: {}, deadlineMs: 0 })
      clearUi(s.attemptId)
      setLocal(null)
      return setView({ k: 'gate' })
    }
    // Học viên: lượt đã được nộp ở nơi khác, lấy kết quả có sẵn.
    const old = await fetchMine().catch(() => null)
    const result = old?.results.find((r) => r.attemptId === s.attemptId)
    if (result) finish(s.attemptId, result)
    else setView({ k: 'intro' })
  }

  if (loading) return <p role="status" className="grid min-h-dvh place-items-center bg-page font-bold text-ink-secondary">Đang tải…</p>
  if (view.k === 'play') return <Session saved={view.saved} onDone={(r) => void done(view.saved, r)} />

  const failureText = failure && (failure.search === undefined || failure.search === params.toString()) ? failure.text : null
  return (
    <Shell account={view.k !== 'gate'}>
      {view.k === 'busy' && <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang lấy kết quả…</p>}
      {view.k === 'gate' && <GuestGate />}
      {view.k === 'claimError' && (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Chưa lấy được kết quả</h1>
          <p className="font-semibold text-ink-secondary">{view.text}</p>
          <button type="button" onClick={() => void claim(view.saved)} className={pillNeutral}>Thử lại</button>
        </section>
      )}
      {view.k === 'result' && (
        <div className="flex flex-col gap-4">
          {view.result ? <ResultCard result={view.result} notice={view.notice} celebrate={!view.notice} /> : <p role="status" className={panelCard}>{view.notice}</p>}
          {view.retryTestId !== undefined && <button type="button" onClick={() => void showExhausted(view.retryTestId, view.notice ?? START_EXHAUSTED)} className={`${pillNeutral} self-center`}>Thử lại</button>}
          {!view.result && <Link to="/khoa-hoc" className={`${pillNeutral} self-center`}>Xem các khóa học</Link>}
          <Link to="/kiem-tra-dau-vao" onClick={() => { setFailure(null); setView({ k: 'intro' }) }} className={`${pillNeutral} self-center`}>Chọn đề khác</Link>
        </div>
      )}
      {view.k === 'intro' && (local?.started ? (
        <section className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Kiểm tra đầu vào</h1>
          <p className="font-semibold text-ink-secondary">{local.started.title}</p>
          <button type="button" onClick={() => local.started && setView({ k: 'play', saved: { ...local, started: local.started } })} className={pillPrimary}>Tiếp tục bài đang làm</button>
          <Link to="/khoa-hoc" className={pillNeutral}>Để sau</Link>
        </section>
      ) : tests.isError ? (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Chưa tải được đề kiểm tra</h1>
          <p className="font-semibold text-ink-secondary">{inlineMessage(tests.error)}</p>
          <button type="button" onClick={() => void tests.refetch()} disabled={tests.isFetching} className={pillNeutral}>Thử lại</button>
        </section>
      ) : tests.isSuccess ? (
        <Picker tests={tests.data} results={user ? mine.data?.results ?? [] : []} isGuest={!user} starting={starting} error={failureText} onStart={(id) => void start(id)} />
      ) : <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang tải…</p>)}
    </Shell>
  )
}
