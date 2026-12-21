import { useEffect, useReducer, useRef, useState } from 'react'
import mic from '../../assets/icons/mic.svg'
import { Icon } from '../../components/Icon'
import { ApiError } from '../../lib/api'
import { useSaveAttempt, useWordProgress } from './api'
import { PRONUNCIATION } from './config'
import { usePronunciation } from './context'
import { ipaPerPhone, phoneIpa } from './ipa'
import type { WordResult } from './protocol'
import type { Recording } from './recorder'
import { ERROR_TEXT, saveData, scoreText, toPanelError, tone, type PanelError } from './scoreUi'

// FR-AI-05, D-173: luyện phát âm trong popup giải nghĩa. Ba trạng thái theo Figma "Giải nghĩa từ và luyện phát âm":
// Giải nghĩa (nút luyện) → Đang thu → Kết quả. Engine chấm theo cấu hình (D-242: mặc định máy chủ chấm, không lưu âm thanh), rồi lưu điểm (D-238).

type State =
  | { phase: 'idle'; error: PanelError | null }
  | { phase: 'loading' } // thử tải lại mô hình trước khi thu, khi lần làm nóng trước đã lỗi
  | { phase: 'recording' }
  | { phase: 'scoring' }
  | { phase: 'result'; result: WordResult }

type ModelState = 'loading' | 'ready' | 'failed'

type Action = { type: 'load' } | { type: 'record' } | { type: 'recorded' } | { type: 'scored'; result: WordResult } | { type: 'fail'; error: PanelError }

function reducer(_: State, a: Action): State {
  switch (a.type) {
    case 'load':
      return { phase: 'loading' }
    case 'record':
      return { phase: 'recording' }
    case 'recorded':
      return { phase: 'scoring' }
    case 'scored':
      return { phase: 'result', result: a.result }
    case 'fail':
      return { phase: 'idle', error: a.error }
  }
}

const saveErrorText = (e: unknown) =>
  e instanceof ApiError && e.status === 429
    ? 'Bạn luyện hơi nhanh, chờ một lát rồi thử lại nhé. Điểm lượt này chưa được lưu.'
    : 'Chưa lưu được kết quả. Điểm vẫn hiện ở đây.'

const primaryBtn = 'inline-flex h-12 items-center gap-2 rounded-full bg-brand-strong px-5 text-sm font-bold text-white'
const secondaryBtn = 'inline-flex h-12 items-center rounded-full border border-line-brand bg-surface px-5 text-sm font-bold text-brand-strong'

export function PronunciationPanel({ glossaryId, phones, stressedPhones, phrase }: { glossaryId: number; phones: string; stressedPhones?: string | null; phrase: string }) {
  const ipaOf = ipaPerPhone(phones, stressedPhones) // D-241: ô điểm từng âm hiện ký hiệu IPA
  const deps = usePronunciation()
  const [engine] = useState(deps.engine)
  const [state, dispatch] = useReducer(reducer, { phase: 'idle', error: null })
  const [model, setModelState] = useState<ModelState>('loading')
  // Bản ref để nút bấm đọc được trạng thái mới nhất ngay cả khi React chưa vẽ lại.
  const modelRef = useRef<ModelState>('loading')
  const setModel = (m: ModelState) => {
    modelRef.current = m
    setModelState(m)
  }
  const progress = useWordProgress(glossaryId)
  const save = useSaveAttempt(glossaryId)
  const root = useRef<HTMLElement>(null)
  const main = useRef<HTMLButtonElement>(null)
  const recording = useRef<Recording | null>(null)
  const alive = useRef(true)

  const warm = () => {
    setModel('loading')
    const p = engine.warmup()
    p.then(
      () => alive.current && setModel('ready'),
      () => alive.current && setModel('failed'),
    )
    return p
  }

  // system-design 5.9: tải và làm nóng mô hình ngay khi mở popup để lúc chấm không phải chờ.
  useEffect(() => {
    alive.current = true
    if (saveData()) setModel('failed')
    else void warm().catch(() => undefined)
    return () => {
      alive.current = false
      recording.current?.cancel() // đóng popup khi đang thu: tắt micro
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ chạy khi mở popup
  }, [])

  // Nút vừa bấm biến mất khi đổi trạng thái: đưa focus về nút chính mới để bẫy focus của popup vẫn giữ được.
  const shownPhase = useRef(state.phase)
  useEffect(() => {
    if (shownPhase.current === state.phase) return
    shownPhase.current = state.phase
    const a = document.activeElement
    if (a && a !== document.body && !root.current?.contains(a)) return
    ;(main.current ?? root.current)?.focus()
  }, [state.phase])

  const fail = (e: unknown) => {
    const err = toPanelError(e)
    if (alive.current && err) dispatch({ type: 'fail', error: err })
  }

  const start = async () => {
    window.speechSynthesis?.cancel() // không thu lẫn giọng đọc mẫu
    save.reset()
    if (modelRef.current === 'failed') {
      // Lần trước tải mô hình lỗi: thử lại trước, đừng bắt học viên đọc rồi mới báo lỗi.
      dispatch({ type: 'load' })
      try {
        await warm()
      } catch (e) {
        return fail(e)
      }
      if (!alive.current) return
    } // đang tải thì cứ thu song song; score() tự chờ mô hình xong
    dispatch({ type: 'record' })
    let audio: Float32Array
    try {
      const rec = await deps.recorder().start(PRONUNCIATION.maxRecordMs)
      if (!alive.current) return rec.cancel()
      recording.current = rec
      audio = await rec.result
    } catch (e) {
      return fail(e)
    } finally {
      recording.current = null
    }
    if (!alive.current) return
    dispatch({ type: 'recorded' })
    try {
      const result = await engine.score(audio, phones)
      if (!alive.current) return
      setModel('ready')
      dispatch({ type: 'scored', result })
      save.mutate(Math.max(0, Math.min(100, Math.round(result.wordScore))))
    } catch (e) {
      fail(e)
    }
  }

  const best = save.data?.bestScore ?? (progress.data?.practiced ? progress.data.bestScore : null)
  const bestLine = best != null && (
    <p className="text-sm font-bold text-ink-secondary">
      Điểm cao nhất: <strong className="tabular-nums text-ink">{best}</strong>
    </p>
  )

  return (
    <section ref={root} tabIndex={-1} aria-label="Luyện phát âm" className="flex flex-col gap-3 rounded-md border-[1.5px] border-line-brand bg-subtle p-3 outline-none">
      {state.phase === 'idle' && (
        <>
          <div className="flex flex-wrap items-center gap-3">
            <button ref={main} type="button" onClick={start} className={primaryBtn}>
              <Icon src={mic} size={18} />
              Luyện phát âm
            </button>
            {bestLine}
          </div>
          {state.error && (
            <p role="alert" className="text-sm font-bold text-danger-fg">
              {ERROR_TEXT[state.error]}
            </p>
          )}
        </>
      )}

      {state.phase === 'loading' && (
        <p role="status" className="font-extrabold text-ink">
          Đang tải mô hình chấm phát âm…
        </p>
      )}

      {state.phase === 'recording' && (
        <div className="flex flex-wrap items-center gap-3">
          <span aria-hidden="true" className="relative flex h-3 w-3">
            <span className="absolute inline-flex h-full w-full rounded-full bg-danger opacity-75 motion-safe:animate-ping" />
            <span className="relative inline-flex h-3 w-3 rounded-full bg-danger" />
          </span>
          <div className="flex min-w-0 flex-1 flex-col">
            <p role="status" className="font-extrabold text-ink">
              Đang thu…
            </p>
            <p className="break-words text-sm font-semibold text-ink-secondary">
              Đọc “{phrase}”, tự dừng sau {PRONUNCIATION.maxRecordMs / 1000} giây
            </p>
          </div>
          <button ref={main} type="button" onClick={() => recording.current?.stop()} className={secondaryBtn}>
            Dừng
          </button>
        </div>
      )}

      {state.phase === 'scoring' && (
        <p role="status" className="font-extrabold text-ink">
          {model === 'ready' ? 'Đang chấm…' : 'Đang tải mô hình chấm phát âm…'}
        </p>
      )}

      {state.phase === 'result' && (
        <>
          <div className="flex flex-wrap items-end gap-x-3 gap-y-1">
            <p aria-label={`Điểm phát âm ${state.result.wordScore} trên 100`} className="flex items-baseline gap-1">
              <span aria-hidden="true" className={`text-5xl font-black tabular-nums ${scoreText(state.result.wordScore)}`}>
                {state.result.wordScore}
              </span>
              <span aria-hidden="true" className="text-sm font-bold text-ink-secondary">
                /100
              </span>
            </p>
            {save.data && save.data.xp > 0 && (
              <p role="status" className="mb-1 inline-flex w-fit items-center rounded-full bg-reward-bg px-3 py-1 text-sm font-black tabular-nums text-reward-fg motion-safe:animate-xp-rise">
                +{save.data.xp} XP
              </p>
            )}
          </div>
          <ul aria-label="Điểm từng âm" className="flex flex-wrap gap-2">
            {state.result.phones.map((p, i) => (
              <li key={i} className={`flex min-w-12 flex-col items-center rounded-sm border-[1.5px] px-2.5 py-1 ${tone(p.score)}`}>
                <span className="font-black">{ipaOf[i] ?? phoneIpa(p.phone)}</span>
                <span className="text-xs font-bold tabular-nums">{p.score}</span>
                {p.heardAs && <span className="text-xs font-semibold">nghe như {phoneIpa(p.heardAs)}</span>}
              </li>
            ))}
          </ul>
          {bestLine}
          {save.isError && (
            <p role="alert" className="text-sm font-bold text-danger-fg">
              {saveErrorText(save.error)}
            </p>
          )}
          <div>
            <button ref={main} type="button" onClick={start} className={primaryBtn}>
              <Icon src={mic} size={18} />
              Thử lại
            </button>
          </div>
        </>
      )}
    </section>
  )
}
