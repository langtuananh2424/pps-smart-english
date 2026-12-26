import { useEffect, useRef, useState } from 'react'
import mic from '../../../assets/icons/mic.svg'
import { Icon } from '../../../components/Icon'
import { PRONUNCIATION } from '../../pronunciation/config'
import { ipaPerPhone, phoneIpa, toIpa } from '../../pronunciation/ipa'
import { usePronunciation } from '../../pronunciation/context'
import { MODEL_PHONES } from '../../pronunciation/phones'
import type { Recording } from '../../pronunciation/recorder'
import { ERROR_TEXT, saveData, scoreText, toPanelError, tone, type PanelError } from '../../pronunciation/scoreUi'
import type { Answer, QuestionProps } from '../types'

// D-240 (FR-AI-05): đọc to một từ, chấm bằng cùng engine với popup giải nghĩa (D-242: mặc định gửi đoạn đọc lên máy chủ chấm, không lưu);
// câu trả lời là điểm cả từ và từng âm. Máy chủ quyết đúng/sai theo ngưỡng cấu hình khi kiểm tra hoặc nộp bài.

interface PhoneAnswer {
  phone: string
  score: number
  heardAs: string | null
}
interface PronounceAnswer {
  score: number
  phones: PhoneAnswer[]
}

export const pronounceAnswered = (v: Answer | undefined) => typeof v?.score === 'number' && Array.isArray(v.phones)

const resultOf = (v: Answer | undefined): PronounceAnswer | null => (pronounceAnswered(v) ? (v as unknown as PronounceAnswer) : null)

type Phase = 'idle' | 'loading' | 'recording' | 'scoring'

const primaryBtn = 'inline-flex h-12 items-center gap-2 rounded-full bg-brand-strong px-5 text-sm font-bold text-white disabled:opacity-50'
const secondaryBtn = 'inline-flex h-12 items-center rounded-full border border-line-brand bg-surface px-5 text-sm font-bold text-brand-strong'

export function PronounceWord({ question, value, onChange, disabled }: QuestionProps) {
  const deps = usePronunciation()
  const [supported] = useState(deps.supported)
  const [engine] = useState(deps.engine)
  const [phase, setPhase] = useState<Phase>('idle')
  const [error, setError] = useState<PanelError | null>(null)
  const modelReady = useRef<'loading' | 'ready' | 'failed'>('loading')
  const recording = useRef<Recording | null>(null)
  const alive = useRef(true)
  const { word, phones, stressedPhones } = (question.payload ?? {}) as { word?: string; phones?: string; stressedPhones?: string }
  // D-241: học viên thấy IPA chuẩn (/həˈloʊ/) dựng từ CMUdict; phones (token IPA espeak, D-242) để chấm và hiện ô từng âm
  const ipa = toIpa(phones, stressedPhones)
  const ipaOf = phones ? ipaPerPhone(phones, stressedPhones) : []
  const result = resultOf(value)

  const warm = () => {
    modelReady.current = 'loading'
    const p = engine.warmup()
    p.then(
      () => {
        modelReady.current = 'ready'
      },
      () => {
        modelReady.current = 'failed'
      },
    )
    return p
  }

  // Làm nóng mô hình khi câu hiện ra để lúc chấm không phải chờ; màn xem trước của CMS (disabled) và chế độ tiết kiệm dữ liệu thì không.
  useEffect(() => {
    alive.current = true
    if (!disabled && supported && phones && !saveData()) void warm().catch(() => undefined)
    return () => {
      alive.current = false
      recording.current?.cancel() // chuyển câu khi đang thu: tắt micro
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ chạy khi câu hiện ra
  }, [])

  const fail = (e: unknown) => {
    const err = toPanelError(e)
    if (!alive.current) return
    setPhase('idle')
    if (err) setError(err)
  }

  const start = async () => {
    if (!phones) return
    window.speechSynthesis?.cancel()
    setError(null)
    if (modelReady.current === 'failed') {
      setPhase('loading')
      try {
        await warm()
      } catch (e) {
        return fail(e)
      }
      if (!alive.current) return
    }
    setPhase('recording')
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
    setPhase('scoring')
    try {
      const r = await engine.score(audio, phones)
      if (!alive.current) return
      const clamp = (n: number) => Math.max(0, Math.min(100, Math.round(n)))
      onChange({ score: clamp(r.wordScore), phones: r.phones.map((p) => ({ phone: p.phone, score: clamp(p.score), heardAs: p.heardAs && MODEL_PHONES.has(p.heardAs) ? p.heardAs : null })) })
      setPhase('idle')
    } catch (e) {
      fail(e)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-col items-center gap-1 rounded-md bg-subtle px-4 py-5 text-center">
        <p lang="en" className="break-words text-5xl font-black text-ink sm:text-6xl">
          {word}
        </p>
        {ipa && <p className="text-xl font-bold text-ink-secondary sm:text-2xl">/{ipa}/</p>}
      </div>

      {!supported ? (
        <p role="alert" className="text-center text-sm font-bold text-danger-fg">
          Trình duyệt này chưa thu âm được để chấm phát âm. Hãy mở bằng Chrome, Edge hoặc Safari bản mới.
        </p>
      ) : !phones ? (
        <p role="alert" className="text-center text-sm font-bold text-danger-fg">
          {ERROR_TEXT.unknown_phone}
        </p>
      ) : phase === 'recording' ? (
        <div className="flex flex-wrap items-center justify-center gap-3">
          <span aria-hidden="true" className="relative flex h-3 w-3">
            <span className="absolute inline-flex h-full w-full rounded-full bg-danger opacity-75 motion-safe:animate-ping" />
            <span className="relative inline-flex h-3 w-3 rounded-full bg-danger" />
          </span>
          <div className="flex min-w-0 flex-col">
            <p role="status" className="font-extrabold text-ink">
              Đang thu…
            </p>
            <p className="text-sm font-semibold text-ink-secondary">Tự dừng sau {PRONUNCIATION.maxRecordMs / 1000} giây</p>
          </div>
          <button type="button" onClick={() => recording.current?.stop()} className={secondaryBtn}>
            Dừng
          </button>
        </div>
      ) : phase === 'loading' || phase === 'scoring' ? (
        <p role="status" className="text-center font-extrabold text-ink">
          {phase === 'scoring' && modelReady.current === 'ready' ? 'Đang chấm…' : 'Đang tải mô hình chấm phát âm…'}
        </p>
      ) : (
        <div className="flex flex-col items-center gap-2">
          <div>
            <button type="button" onClick={start} disabled={disabled} className={primaryBtn}>
              <Icon src={mic} size={18} />
              {result ? 'Đọc lại' : 'Bấm để đọc'}
            </button>
          </div>
          {error && (
            <p role="alert" className="text-center text-sm font-bold text-danger-fg">
              {ERROR_TEXT[error]}
            </p>
          )}
        </div>
      )}

      {result && phase === 'idle' && (
        <div className="flex flex-col items-center gap-2">
          <p aria-label={`Điểm phát âm ${result.score} trên 100`} className="flex items-baseline gap-1">
            <span aria-hidden="true" className={`text-4xl font-black tabular-nums ${scoreText(result.score)}`}>
              {result.score}
            </span>
            <span aria-hidden="true" className="text-sm font-bold text-ink-secondary">
              /100
            </span>
          </p>
          <ul aria-label="Điểm từng âm" className="flex flex-wrap justify-center gap-2">
            {result.phones.map((p, i) => (
              <li key={i} className={`flex min-w-12 flex-col items-center rounded-sm border-[1.5px] px-2.5 py-1 ${tone(p.score)}`}>
                <span className="font-black">{ipaOf[i] ?? phoneIpa(p.phone)}</span>
                <span className="text-xs font-bold tabular-nums">{p.score}</span>
                {p.heardAs && <span className="text-xs font-semibold">nghe như {phoneIpa(p.heardAs)}</span>}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
