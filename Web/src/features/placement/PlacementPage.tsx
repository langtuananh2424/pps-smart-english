import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { ApiError } from '../../lib/api'
import { fromItems } from '../practice/api'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { fetchAttempt, fetchMine, fetchMyLive, isNetworkError, startPlacement, useMyPlacement, usePlacementTests } from './api'
import { inlineMessage, startFailure } from './errors'
import { isBadLink, LinkEntry } from './LinkEntry'
import { LiveFlow } from './LiveFlow'
import { Picker } from './Picker'
import { ResultCard } from './ResultCard'
import { ResumeForm } from './ResumeForm'
import { Session } from './Session'
import { panelCard, Shell } from './Shell'
import { clearLive, clearLocal, clearOtherWriting, clearResultRef, clearWritingLocal, isStaleGuest, loadLive, loadLocal, loadResultRef, loadWritingLocal, saveLive, saveLocal, saveResultRef, saveWritingLocal } from './store'
import type { AttemptRef, Contact, PlacementResult, Saved, Started, Submitted } from './types'

type Playable = Saved & { started: Started }
type View =
  | { k: 'intro' }
  | { k: 'play'; saved: Playable }
  | { k: 'busy' }
  | { k: 'loadError'; ref: AttemptRef; text: string }
  | { k: 'result'; result: PlacementResult | null; guest?: boolean; notice?: string; retryTestId?: number }

const START_EXHAUSTED = 'Bạn đã hết lượt làm lại đề này.'
const GONE = 'Lượt làm bài này không còn hiệu lực (có thể đã quá hạn lưu). Bạn có thể làm bài mới.'
const FIELDS = ['fullName', 'phone']

function exhaustedTestId(e: unknown) {
  if (e instanceof ApiError && e.details && typeof e.details === 'object' && 'testId' in e.details && typeof e.details.testId === 'number') return e.details.testId
}

const isFieldError = (e: unknown): e is ApiError =>
  e instanceof ApiError && e.status === 400 && !!e.details && typeof e.details === 'object' && FIELDS.some((f) => f in (e.details as object))

// Lượt cần đọc lại kết quả khi mở trang: bản lưu "đã nộp" của phiên bản trước, hoặc kết quả khách vừa làm trong tab này.
function pendingResult(hasLink: boolean): AttemptRef | null {
  if (hasLink) return null // mở link thì vào thẳng form của link
  const saved = loadLocal()
  if (saved) return saved.submitted ? saved : null
  const ref = loadResultRef()
  return ref && ref.attemptId !== loadLive()?.attemptId ? ref : null // lượt bằng link có màn riêng
}

// /kiem-tra-dau-vao (FR-TEST-01/02, FR-GOAL-03). Công khai: khách nhập họ tên, số điện thoại rồi làm và xem kết quả ngay (D-262).
export function PlacementPage() {
  const { user, loading } = useAuth()
  const qc = useQueryClient()
  const [params, setParams] = useSearchParams()
  const [pending] = useState(() => pendingResult(params.has('link')))
  const [view, setView] = useState<View>({ k: pending ? 'busy' : 'intro' })
  const [local, setLocal] = useState(() => {
    const saved = loadLocal()
    if (saved && isStaleGuest(saved)) {
      clearLocal(saved.attemptId)
      return null
    }
    return saved && !saved.submitted ? saved : null
  })
  const [starting, setStarting] = useState(false)
  const [failure, setFailure] = useState<{ text: string; search?: string } | null>(null)
  const booted = useRef(false)
  // Chỉ giữ trong bộ nhớ khi chưa bắt đầu được (đề ngừng mở); bắt đầu rồi thì bỏ, máy dùng chung không lộ số của người trước.
  const contact = useRef<Contact | null>(null)
  const mine = useMyPlacement(!!user)
  const linkToken = params.get('link')
  const byCode = params.has('vao-thi')
  // Lượt làm bằng link: khách giữ trên máy, học viên hỏi máy chủ (không lưu gì thêm).
  const [liveRef, setLive] = useState(loadLive)
  const [skipLive, setSkipLive] = useState(false)
  const [preferLive, setPreferLive] = useState(false) // vừa vào bằng mã: hiện đúng bài đó
  const myLive = useQuery({ queryKey: ['placement', 'my-live'], queryFn: fetchMyLive, enabled: !!user && !liveRef && !skipLive, staleTime: Infinity, gcTime: 0, retry: false, refetchOnWindowFocus: false })
  const myId = user && !skipLive ? myLive.data?.attemptId : null
  const active: AttemptRef | null = liveRef && (liveRef.guestToken || user) ? liveRef : myId ? { attemptId: myId } : null
  // Lượt của học viên chỉ hiện cho đúng người đang đăng nhập; bản lưu vẫn giữ để họ đăng nhập lại làm tiếp.
  const mineToResume = local && (local.guestToken || (user && (local.userId ?? user.id) === user.id)) ? local : null
  const resumable = mineToResume?.started ? { ...mineToResume, started: mineToResume.started } : null
  const tests = usePlacementTests(!loading && ((view.k === 'intro' && !resumable && !active && !linkToken && !byCode) || view.k === 'result'))

  const showExhausted = useCallback(async (testId: number | undefined, notice: string) => {
    setView({ k: 'busy' })
    const mine = testId === undefined ? null : await fetchMine().catch(() => null)
    const result = mine?.results.find((r) => r.testId === testId) ?? null
    setView({ k: 'result', result, notice, retryTestId: result ? undefined : testId })
  }, [])

  // Kết quả đã chốt: dọn localStorage, làm mới các màn dùng band (trang chủ, thống kê bài tập, gợi ý khóa).
  const finish = useCallback((ref: AttemptRef, result: PlacementResult) => {
    clearLocal(ref.attemptId)
    setLocal(null)
    if (ref.guestToken) saveResultRef(ref)
    else void qc.invalidateQueries({ queryKey: ['me'] })
    setView({ k: 'result', result, guest: !!ref.guestToken })
  }, [qc])

  const readResult = useCallback(async (ref: AttemptRef) => {
    setView({ k: 'busy' })
    try {
      const { result } = await fetchAttempt(ref.attemptId, ref.guestToken)
      if (result) finish(ref, result)
      else setView({ k: 'intro' })
    } catch (e) {
      if (e instanceof ApiError && (e.status === 404 || e.status === 403)) {
        clearLocal(ref.attemptId)
        clearResultRef()
        setLocal(null)
        setFailure({ text: GONE })
        setView({ k: 'intro' })
      } else setView({ k: 'loadError', ref, text: isNetworkError(e) ? 'Mất kết nối, kiểm tra mạng rồi thử lại.' : inlineMessage(e) })
    }
  }, [finish])

  // Chờ biết phiên đăng nhập để lượt của học viên đi kèm Bearer.
  useEffect(() => {
    if (loading || booted.current) return
    booted.current = true
    if (pending) void readResult(pending)
  }, [loading, pending, readResult])

  const start = async (testId: number, who: Contact) => {
    contact.current = who
    setStarting(true)
    setFailure(null)
    try {
      const st = await startPlacement(testId, who, linkToken ?? undefined)
      contact.current = null
      clearResultRef()
      const prev = loadLocal()
      if (prev && prev.attemptId !== st.attemptId) clearLocal(prev.attemptId)
      clearOtherWriting(st.attemptId)
      // Cùng một lượt thì bản trên máy mới hơn nháp server (mỗi thay đổi lưu ngay).
      const saved: Playable = prev?.attemptId === st.attemptId && !prev.submitted && prev.started
        ? { ...prev, started: prev.started }
        : { attemptId: st.attemptId, guestToken: st.guestToken, userId: st.guestToken ? undefined : user?.id, submitted: false, started: st, answers: fromItems(st.draftAnswers), deadlineMs: Date.now() + st.remainingSec * 1000 }
      if (st.live) saved.started.live = true
      saveLocal(saved)
      if (saved.guestToken) saveResultRef(saved)
      if (st.live) {
        setLive({ attemptId: saved.attemptId, guestToken: saved.guestToken })
        if (saved.guestToken) saveLive(saved)
        else clearLive()
        setSkipLive(false)
      }
      if (linkToken) setParams({}, { replace: true }) // bỏ mã link khỏi URL
      setLocal(saved)
      setView({ k: 'play', saved })
    } catch (e) {
      if (isFieldError(e)) return e // form đưa lỗi về đúng ô
      const f = startFailure(e)
      if (isBadLink(e)) void qc.resetQueries({ queryKey: ['placement', 'link'] })
      else if (f === 'exhausted') await showExhausted(exhaustedTestId(e), START_EXHAUSTED)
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

  const discard = (s: Saved) => {
    clearLocal(s.attemptId)
    clearResultRef()
    setLocal(null)
  }

  const resume = (s: Playable) => {
    if (isStaleGuest(s)) return discard(s) // hết giờ trong lúc màn này đang mở
    if (s.guestToken) saveResultRef(s)
    if (linkToken || byCode) setParams({}, { replace: true })
    setView({ k: 'play', saved: s })
  }

  // Rời lượt đang thi: khách xóa khỏi máy, học viên chỉ tạm ẩn trong lần mở này.
  // keepWriting: sắp nhập lại mã nên giữ chữ đã viết trên máy.
  const leaveLive = (ref: AttemptRef, keepWriting = false) => {
    if (ref.guestToken) {
      clearLive()
      clearResultRef()
      if (!keepWriting) clearWritingLocal(ref.attemptId)
      if (local?.attemptId === ref.attemptId) discard(local)
    }
    setLive(null)
    setSkipLive(true)
    setPreferLive(false)
  }

  const resumed = (ref: AttemptRef) => {
    saveLive(ref)
    saveResultRef(ref)
    // Vào bằng mã: bài có thể đã viết tiếp ở máy khác, nên bản của máy chủ thắng chữ cũ chưa gửi trên máy này.
    const written = loadWritingLocal(ref.attemptId)
    if (written) saveWritingLocal(ref.attemptId, written.texts, false)
    const s = loadLocal()
    if (s?.attemptId === ref.attemptId) { // token cũ đã hết hiệu lực
      const next = { ...s, guestToken: ref.guestToken }
      saveLocal(next)
      setLocal(next)
    }
    setLive(ref)
    setPreferLive(true)
    setParams({}, { replace: true })
  }

  const done = (s: Saved, r: Submitted) => {
    if (s.started?.live) {
      clearLocal(s.attemptId)
      clearResultRef()
      setLocal(null)
      const ref = { attemptId: s.attemptId, guestToken: s.guestToken }
      if (ref.guestToken) saveLive(ref)
      else void qc.invalidateQueries({ queryKey: ['me'] })
      setLive(ref)
      return setView({ k: 'intro' })
    }
    if (r.result) return finish(s, r.result)
    return readResult(s) // lượt đã được nộp ở nơi khác (tab khác, máy chủ tự nộp)
  }

  if (loading) return <p role="status" className="grid min-h-dvh place-items-center bg-page font-bold text-ink-secondary">Đang tải…</p>
  if (view.k === 'play') return <Session saved={view.saved} onDone={(r) => void done(view.saved, r)} />

  const failureText = failure && (failure.search === undefined || failure.search === params.toString()) ? failure.text : null
  const contactNow = contact.current ?? { fullName: user?.displayName ?? '', phone: '' }
  if (view.k === 'intro' && !linkToken && !byCode && active && (!resumable || (preferLive && resumable.attemptId !== active.attemptId))) {
    return (
      <LiveFlow
        key={`${active.attemptId}:${active.guestToken ?? ''}`}
        attempt={active}
        onLeave={() => leaveLive(active)}
        onReenter={() => { leaveLive(active, true); setParams({ 'vao-thi': '1' }) }}
        onContinue={resumable?.attemptId === active.attemptId ? () => resume(resumable) : undefined}
      />
    )
  }
  return (
    <Shell>
      {view.k === 'busy' && <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang lấy kết quả…</p>}
      {view.k === 'loadError' && (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Chưa lấy được kết quả</h1>
          <p className="font-semibold text-ink-secondary">{view.text}</p>
          <button type="button" onClick={() => void readResult(view.ref)} className={pillNeutral}>Thử lại</button>
        </section>
      )}
      {view.k === 'result' && (
        <div className="flex flex-col gap-4">
          {view.result ? <ResultCard result={view.result} guest={view.guest} notice={view.notice} celebrate={!view.notice} /> : <p role="status" className={panelCard}>{view.notice}</p>}
          {view.retryTestId !== undefined && <button type="button" onClick={() => void showExhausted(view.retryTestId, view.notice ?? START_EXHAUSTED)} className={`${pillNeutral} self-center`}>Thử lại</button>}
          {!view.result && <Link to="/khoa-hoc" className={`${pillNeutral} self-center`}>Xem các khóa học</Link>}
          <Link to="/kiem-tra-dau-vao" onClick={() => { clearResultRef(); setFailure(null); setView({ k: 'intro' }) }} className={`${pillNeutral} self-center`}>{tests.data?.length === 1 ? 'Làm lại' : 'Chọn đề khác'}</Link>
        </div>
      )}
      {view.k === 'intro' && (linkToken ? (
        <LinkEntry
          token={linkToken}
          isGuest={!user}
          contact={contactNow}
          starting={starting}
          error={failureText}
          onStart={start}
          onDefault={() => setParams({}, { replace: true })}
          resume={resumable || active ? (
            <button type="button" className={`${pillNeutral} self-center`} onClick={() => (resumable ? resume(resumable) : setParams({}, { replace: true }))}>
              {resumable ? 'Tiếp tục bài đang làm' : 'Tiếp tục bài đang thi'}
            </button>
          ) : null}
        />
      ) : byCode ? (
        <ResumeForm onResumed={resumed} onBack={() => setParams({}, { replace: true })} />
      ) : resumable ? (
        <section className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Kiểm tra đầu vào</h1>
          <p className="font-semibold text-ink-secondary">{resumable.started.title}</p>
          <button type="button" onClick={() => resume(resumable)} className={pillPrimary}>Tiếp tục bài đang làm</button>
          {resumable.guestToken && (
            <>
              <p className="text-sm font-semibold text-ink-secondary">Không phải bài của bạn? Làm bài mới sẽ xóa bài đang làm khỏi máy này.</p>
              <button type="button" onClick={() => { discard(resumable); if (liveRef?.attemptId === resumable.attemptId) leaveLive(liveRef) }} className={pillNeutral}>Làm bài mới</button>
            </>
          )}
          <Link to="/khoa-hoc" className={pillNeutral}>Để sau</Link>
        </section>
      ) : user && !skipLive && !liveRef && myLive.isLoading ? <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang tải…</p> : tests.isError ? (
        <section role="alert" className={panelCard}>
          <h1 className="text-2xl font-black text-ink">Chưa tải được đề kiểm tra</h1>
          <p className="font-semibold text-ink-secondary">{inlineMessage(tests.error)}</p>
          <button type="button" onClick={() => void tests.refetch()} disabled={tests.isFetching} className={pillNeutral}>Thử lại</button>
        </section>
      ) : tests.isSuccess ? (
        <div className="flex flex-col gap-4">
          <Picker tests={tests.data} results={user ? mine.data?.results ?? [] : []} isGuest={!user} contact={contactNow} starting={starting} error={failureText} onStart={start} />
          {!user && <Link to="/kiem-tra-dau-vao?vao-thi=1" className="self-center text-sm font-extrabold text-brand-strong underline">Đã có mã dự thi?</Link>}
        </div>
      ) : <p role="status" className="py-10 text-center font-bold text-ink-secondary">Đang tải…</p>)}
    </Shell>
  )
}
