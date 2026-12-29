import { useId, useLayoutEffect, useRef, useState } from 'react'
import { useCamNotice } from '../CamHint'
import { drawLine, popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, CheckState, Id, QuestionProps } from '../types'

type Pairs = Record<string, Id>
type Option = { id: Id; text: string }
type Side = 'left' | 'right'
type Selection = { questionId: number; side: Side; id: string }
type Point = { x: number; y: number }
type PairResult = 'correct' | 'incorrect'

const emptyOptions: Option[] = []
const pairsOf = (v: Answer | undefined) => (v?.matches ?? {}) as Pairs
const pairStyle = {
  linked: {
    option: 'border-brand bg-page',
    dot: 'border-brand-strong bg-brand-strong',
    line: 'stroke-brand-strong',
  },
  correct: {
    option: 'border-success bg-success-bg',
    dot: 'border-success-fg bg-success-fg',
    line: 'stroke-success-fg',
  },
  incorrect: {
    option: 'border-danger bg-danger-bg',
    dot: 'border-danger-fg bg-danger-fg',
    line: 'stroke-danger-fg',
  },
}

function optionsOf(question: QuestionProps['question']) {
  const { items: left = emptyOptions, options: right = emptyOptions } = question.payload as { items?: Option[]; options?: Option[] }
  return { left, right }
}
const reuseOf = (question: QuestionProps['question']) => !!question.payload?.reuse

export const linesAnswered = (v: Answer | undefined) => Object.keys(pairsOf(v)).length > 0

// reuse=false: mỗi lựa chọn chỉ nối được một mục; reuse=true: nhiều mục cùng nối một lựa chọn.
function allMatched(left: Option[], right: Option[], links: Map<string, Id>, reuse: boolean) {
  if (!left.length || !right.length) return false

  const available = new Set(right.map((option) => String(option.id)))
  const ok = left.map((option) => {
    const connected = links.get(String(option.id))
    return connected != null && (reuse ? available.has(String(connected)) : available.delete(String(connected)))
  })
  // reuse=false mà nhiều mục hơn lựa chọn: hết lựa chọn (không còn nước đi) cũng coi là đủ để kiểm tra.
  return ok.every(Boolean) || (!reuse && left.length > right.length && available.size === 0 && ok.filter(Boolean).length === right.length)
}

export function linesComplete(question: QuestionProps['question'], value: Answer | undefined) {
  const { left, right } = optionsOf(question)
  return allMatched(left, right, new Map(Object.entries(pairsOf(value))), reuseOf(question))
}

function checkedPairs(links: Map<string, Id>, checkState?: CheckState) {
  const results = new Map<string, PairResult>()
  if (!checkState) return results

  if (checkState.correct) {
    for (const leftId of links.keys()) results.set(leftId, 'correct')
  } else if (checkState.checksLeft <= 0 && checkState.correctAnswer?.matches) {
    const expected = new Map(Object.entries(pairsOf(checkState.correctAnswer)))
    for (const [leftId, rightId] of links) {
      const target = expected.get(leftId)
      if (target != null) results.set(leftId, String(target) === String(rightId) ? 'correct' : 'incorrect')
    }
  }
  return results
}

function Matches({ links, left, right, results }: {
  links: Map<string, Id>; left: Option[]; right: Option[]; results: Map<string, PairResult>
}) {
  const svg = useRef<SVGSVGElement>(null)
  const seen = useRef<Set<string>>(new Set())
  const [points, setPoints] = useState<Map<string, Point>>(() => new Map())

  useLayoutEffect(() => {
    const currentKeys = new Set(Array.from(links, ([l, r]) => `${l}:${r}`))
    const paths = svg.current?.querySelectorAll<SVGPathElement>('path[data-match-line]') ?? []
    for (const path of paths) {
      const key = path.dataset.matchLine!
      if (!seen.current.has(key)) drawLine(path)
    }
    seen.current = currentKeys
  }, [links, points])

  useLayoutEffect(() => {
    const board = svg.current?.parentElement
    if (!board) return

    const dots = Array.from(board.querySelectorAll<HTMLElement>('[data-match-dot]'))
    function measure() {
      if (!board) return
      const bounds = board.getBoundingClientRect()
      const next = new Map<string, Point>()
      for (const dot of dots) {
        const { left, top, width, height } = dot.getBoundingClientRect()
        next.set(dot.dataset.matchDot!, {
          x: left + width / 2 - bounds.left,
          y: top + height / 2 - bounds.top,
        })
      }
      setPoints(next)
    }

    measure()
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(measure)
    observer.observe(board)
    for (const button of board.querySelectorAll('button')) observer.observe(button)
    return () => observer.disconnect()
  }, [left, right])

  return (
    <svg ref={svg} aria-hidden="true" focusable="false" className="pointer-events-none absolute inset-0 z-10 size-full overflow-visible fill-none">
      {Array.from(links, ([leftId, rightId]) => {
        const start = points.get(`left:${leftId}`)
        const end = points.get(`right:${rightId}`)
        if (!start || !end) return null
        const result = results.get(leftId)
        const middle = (start.x + end.x) / 2
        const path = `M ${start.x} ${start.y} C ${middle} ${start.y} ${middle} ${end.y} ${end.x} ${end.y}`
        return (
          <g key={leftId} data-match-result={result}>
            <path d={path} className="stroke-surface" strokeWidth={7} />
            <path
              d={path}
              data-match-line={`${leftId}:${rightId}`}
              className={pairStyle[result ?? 'linked'].line}
              strokeWidth={2.5}
            />
          </g>
        )
      })}
    </svg>
  )
}

export function MatchLines({ question, value, onChange, disabled, checkState }: QuestionProps) {
  const sfx = useSfx()
  const camNotice = useCamNotice()
  const instructionId = useId()
  const [selection, setSelection] = useState<Selection>()
  const [notice, setNotice] = useState<{ text: string; visible?: boolean }>()
  const links = new Map(Object.entries(pairsOf(value)))
  const { left, right } = optionsOf(question)
  const reuse = reuseOf(question)
  const complete = allMatched(left, right, links, reuse)
  const results = checkedPairs(links, checkState)
  const shown = new Map(Array.from(links, ([leftId, rightId]) => [String(rightId), leftId])) // bên phải hiện mục nối tới
  const owners = reuse ? new Map<string, string>() : shown // chỉ khi không reuse mới đẩy mục cũ ra
  const selectedSide = selection?.side === 'left' ? left : right
  const selected = !disabled && selection?.questionId === question.id && selectedSide.some((item) => String(item.id) === selection.id)
    ? selection
    : undefined

  function choose(side: Side, option: Option, target: HTMLElement) {
    popBounce(target)
    const id = String(option.id)
    if (!selected || selected.side === side) {
      sfx('pop')
      setSelection(selected?.id === id ? undefined : { questionId: question.id, side, id })
      setNotice(undefined)
      camNotice(null)
      return
    }

    const leftId = side === 'left' ? id : selected.id
    const rightId = side === 'right' ? id : selected.id
    const leftOption = left.find((item) => String(item.id) === leftId)
    const rightOption = right.find((item) => String(item.id) === rightId)
    if (!leftOption || !rightOption) return

    const owner = owners.get(rightId)
    camNotice(null)

    if (owner === leftId || (reuse && links.get(leftId) != null && String(links.get(leftId)) === rightId)) {
      links.delete(leftId)
      setNotice({ text: `Đã bỏ nối “${leftOption.text}” với “${rightOption.text}”.` })
    } else {
      if (owner != null) links.delete(owner)
      links.set(leftId, rightOption.id)
      setNotice({ text: `Đã nối “${leftOption.text}” với “${rightOption.text}”.` })
    }
    sfx('pop')
    setSelection(undefined)
    onChange(links.size ? { matches: Object.fromEntries(links) } : undefined)
  }

  function column(side: Side, options: Option[]) {
    return (
      <div role="group" aria-label={side === 'left' ? 'Các vế bên trái' : 'Các vế bên phải'} className="flex min-w-0 flex-col gap-2 md:gap-3">
        {options.map((option, index) => {
          const id = String(option.id)
          const partnerId = side === 'left' ? links.get(id) : shown.get(id)
          const partner = (side === 'left' ? right : left).find((item) => partnerId != null && String(item.id) === String(partnerId))
          const result = partner && results.get(side === 'left' ? id : String(partner.id))
          const descriptionId = `${instructionId}-${side}-${index}`
          const active = selected?.side === side && selected.id === id
          const linked = pairStyle[result ?? 'linked']
          const style = active || partner ? linked.option : 'border-line bg-surface'
          const dotSide = side === 'left' ? '-right-1.5' : '-left-1.5'
          const dotFill = active || partner ? linked.dot : 'border-ink-secondary bg-surface'

          return (
            <div key={id}>
              <button
                type="button"
                disabled={disabled}
                aria-pressed={active}
                aria-describedby={partner ? descriptionId : undefined}
                onClick={(e) => choose(side, option, e.currentTarget)}
                className={`relative min-h-16 w-full break-words rounded-md border ${side === 'left' ? 'pl-2 pr-3' : 'pl-3 pr-2'} py-2.5 text-left text-[15px] font-extrabold leading-5 sm:text-base text-ink enabled:hover:border-brand motion-safe:transition-[transform,colors] motion-safe:active:scale-[0.985] sm:px-4 ${style} ${active ? 'focus-halo-pulse' : ''}`}
              >
                {option.text}
                <span
                  data-match-dot={`${side}:${id}`}
                  aria-hidden="true"
                  className={`absolute top-1/2 z-20 size-3 -translate-y-1/2 rounded-full border-2 motion-safe:transition-transform ${active || partner ? 'scale-110' : ''} ${dotSide} ${dotFill}`}
                />
              </button>
              {partner && (
                <span id={descriptionId} className="sr-only">
                  Đã nối với {partner.text}{result === 'correct' ? '. Cặp này đúng.' : result === 'incorrect' ? '. Cặp này sai.' : ''}
                </span>
              )}
            </div>
          )
        })}
      </div>
    )
  }

  return (
    <div role="group" aria-describedby={`${instructionId} ${instructionId}-remove`} className="flex flex-col gap-4">
      <p id={instructionId} className="text-sm font-semibold text-ink-secondary group-data-[check-locked=true]/question:hidden">
        {complete ? 'Chọn lại một mục đã nối để đổi cặp.' : 'Chọn một mục ở mỗi cột để nối cặp.'}
      </p>
      <span id={`${instructionId}-remove`} className="sr-only">Chọn lại hai mục của một cặp để bỏ nối.</span>
      <div className="relative grid grid-cols-2 items-start gap-x-6 sm:gap-x-[clamp(54px,15%,152px)]">
        {column('left', left)}
        {column('right', right)}
        {links.size > 0 && <Matches links={links} left={left} right={right} results={results} />}
      </div>
      <span role="status" className="sr-only">{notice?.text}</span>
    </div>
  )
}
