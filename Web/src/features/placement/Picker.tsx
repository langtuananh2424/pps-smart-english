import { Link, Navigate, useSearchParams } from 'react-router'
import { pillNeutral } from '../practice/questions/ui'
import { Intro, PlacementUnavailable, timeLabel } from './Intro'
import { ResultCard } from './ResultCard'
import { panelCard } from './Shell'
import type { PlacementKind, PlacementResult, PlacementTest } from './types'

const PATH = '/kiem-tra-dau-vao'
const kinds: PlacementKind[] = ['CEFR', 'IELTS']
const kindPath = (kind: PlacementKind) => `${PATH}?dang=${kind.toLowerCase()}`
const testPath = (test: PlacementTest) => `${kindPath(test.kind)}&de=${test.id}`
const tile = 'flex flex-col gap-1 rounded-lg border border-line bg-surface p-5 text-left shadow-edge-card'

interface Props {
  tests: PlacementTest[]
  results: PlacementResult[]
  isGuest: boolean
  starting: boolean
  error: string | null
  onStart: (id: number) => void
}

export function Picker({ tests, results, isGuest, starting, error, onStart }: Props) {
  const [params] = useSearchParams()
  const rawKind = params.get('dang')
  const rawId = params.get('de')
  const kind = kinds.find((item) => item.toLowerCase() === rawKind)
  const choices = tests.filter((test) => test.kind === kind)
  const selected = choices.find((test) => String(test.id) === rawId)

  if (!kind && (rawKind !== null || rawId !== null)) return <Navigate replace to={PATH} />
  if (kind && choices.length === 0) return <Navigate replace to={PATH} />
  if (kind && rawId !== null && !selected) return <Navigate replace to={kindPath(kind)} />
  // Kết quả gần nhất luôn xem lại được ở bước đầu, kể cả khi đề đó đã ngừng xuất bản.
  const latest = !kind && results[0] ? <ResultCard result={results[0]} /> : null
  if (tests.length === 0) return <div className="flex flex-col gap-6">{latest}<PlacementUnavailable /></div>

  if (selected) {
    const previous = results.find((result) => result.testId === selected.id)
    return (
      <div className="flex flex-col gap-4">
        <div className={`mx-auto flex w-full ${previous ? 'max-w-2xl' : 'max-w-lg'}`}>
          <Link to={kindPath(selected.kind)} className={pillNeutral}>Quay lại</Link>
        </div>
        {previous && <ResultCard result={previous} />}
        <Intro test={selected} isGuest={isGuest} retake={!!previous} starting={starting} error={error} onStart={() => onStart(selected.id)} />
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-6">
      {latest}
      <section className={`${panelCard} w-full sm:max-w-2xl`}>
        {kind && <Link to={PATH} className={`${pillNeutral} self-start`}>Quay lại</Link>}
        <h1 className="text-2xl font-black leading-[30px] text-ink">Kiểm tra đầu vào</h1>
        <h2 className="text-lg font-black text-ink">{kind ? `Chọn đề ${kind}` : 'Chọn dạng đề'}</h2>
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        {kind ? (
          <ul className="grid w-full gap-3 sm:grid-cols-2">
            {choices.map((test) => (
              <li key={test.id}>
                <Link to={testPath(test)} className={tile}>
                  <span className="break-words text-lg font-black text-ink">{test.title}</span>
                  <span className="text-sm font-semibold text-ink-secondary">{test.questionCount} câu · {timeLabel(test.timeLimitSec)}</span>
                  {results.some((result) => result.testId === test.id) && <span className="text-sm font-bold text-brand-strong">Đã làm · Xem kết quả</span>}
                </Link>
              </li>
            ))}
          </ul>
        ) : (
          <div className="grid w-full gap-3 sm:grid-cols-2">
            {kinds.map((item) => {
              const count = tests.filter((test) => test.kind === item).length
              return count > 0 ? (
                <Link key={item} to={kindPath(item)} className={tile}>
                  <span className="text-lg font-black text-ink">{item}</span>
                  <span className="text-sm font-semibold text-ink-secondary">{count} đề</span>
                </Link>
              ) : (
                <button key={item} type="button" disabled className={`${tile} opacity-60`}>
                  <span className="text-lg font-black text-ink">{item}</span>
                  <span className="text-sm font-semibold text-ink-secondary">Chưa có đề</span>
                </button>
              )
            })}
          </div>
        )}
      </section>
    </div>
  )
}
