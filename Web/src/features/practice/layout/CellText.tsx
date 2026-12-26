import type { ReactNode } from 'react'
import { SlotText } from './slots'

const BULLET = '- '

// Ô bảng nhiều dòng (D-261): các dòng "- " liền nhau gom thành một danh sách.
export function CellText({ text, cell }: { text: string; cell: (slot: string) => ReactNode }) {
  if (!text.includes('\n') && !text.startsWith(BULLET)) return <SlotText text={text} cell={cell} />
  const blocks: (string | string[])[] = []
  for (const line of text.split(/\r?\n/)) {
    if (!line.trim()) continue
    if (!line.startsWith(BULLET)) blocks.push(line)
    else {
      const last = blocks[blocks.length - 1]
      if (Array.isArray(last)) last.push(line.slice(BULLET.length))
      else blocks.push([line.slice(BULLET.length)])
    }
  }
  return (
    <>
      {blocks.map((b, i) => Array.isArray(b)
        ? <ul key={i} className="list-disc pl-5">{b.map((li, j) => <li key={j}><SlotText text={li} cell={cell} /></li>)}</ul>
        : <div key={i}><SlotText text={b} cell={cell} /></div>)}
    </>
  )
}
