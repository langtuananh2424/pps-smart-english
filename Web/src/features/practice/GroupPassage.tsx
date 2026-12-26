import { memo, useMemo } from 'react'
import { TABLE_HTML } from './html'
import { MarkedPassage } from './MarkedPassage'
import { NO_MARKS, type Marks } from './marks'
import type { BankGroup } from './types'

interface Props {
  group: Pick<BankGroup, 'title' | 'passageHtml'>
  // ielts: thẻ trắng, nhãn bài đọc, chữ cái đoạn ở cột riêng (Figma 283:822); mặc định như khung PPS
  variant?: 'default' | 'ielts'
  label?: string
  // có onMarks thì học viên tô, gạch chân được (chỉ variant ielts)
  marks?: Marks
  onMarks?: (m: Marks) => void
}

// Tailwind xóa kiểu mặc định của tiêu đề và khoảng cách đoạn trong HTML bài đọc.
const PASSAGE_HTML = `${TABLE_HTML} text-base leading-7 text-ink [&_p+p]:mt-3 [&_:is(h2,h3,h4)]:mb-2 [&_:is(h2,h3,h4)]:text-xl [&_:is(h2,h3,h4)]:font-black`
// Tên chỉ là số thứ tự thì trùng với nhãn "Reading Passage 1" phía trên.
const NUMBER_ONLY = /^((reading )?passage|part)\s*\d+$/i

// memo: React 19 ghi lại innerHTML mỗi lần vẽ, làm mất thẻ đánh dấu. html do máy chủ đã làm sạch.
const Html = memo(({ html, className }: { html: string; className: string }) => <div data-passage className={className} dangerouslySetInnerHTML={{ __html: html }} />)

interface Block { letter?: string; html: string }

const LETTER = /^\s*([A-H])\s*[.·:)]\s*/

// Tách chữ cái đầu đoạn ("A · ...", "A. ...") khi các đoạn đánh A, B, C... liên tiếp; không nhận ra thì trả null và giữ nguyên HTML.
export function splitLettered(html: string): Block[] | null {
  const body = new DOMParser().parseFromString(html, 'text/html').body
  if (body.childNodes.length !== body.children.length && [...body.childNodes].some((n) => n.nodeType === 3 && n.textContent?.trim())) return null
  const blocks = [...body.children].map((el): Block => {
    const m = el.tagName === 'P' ? LETTER.exec(el.textContent ?? '') : null
    if (!m) return { html: el.outerHTML }
    let left = m[0].length
    const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT)
    for (let n = walker.nextNode() as Text | null; n && left > 0; n = walker.nextNode() as Text | null) {
      const k = Math.min(left, n.data.length)
      n.data = n.data.slice(k)
      left -= k
    }
    el.querySelectorAll('strong,b').forEach((s) => { if (!s.textContent) s.remove() })
    return { letter: m[1], html: el.innerHTML }
  })
  const letters = blocks.filter((b) => b.letter)
  return letters.length >= 2 && letters.every((b, i) => b.letter === String.fromCharCode(65 + i)) ? blocks : null
}

// Bài đọc dùng chung của nhóm câu (Figma 10.15).
export function GroupPassage({ group, variant = 'default', label, marks = NO_MARKS, onMarks }: Props) {
  const blocks = useMemo(() => (variant === 'ielts' && group.passageHtml ? splitLettered(group.passageHtml) : null), [variant, group.passageHtml])
  if (!group.passageHtml && !group.title) return null
  if (variant === 'ielts') {
    const body = blocks
      ? blocks.map((b, i) => (
          <div key={i} className={b.letter ? 'flex gap-3' : undefined}>
            {b.letter && <span className="w-5 shrink-0 select-none font-extrabold leading-7 text-brand-strong">{b.letter}</span>}
            <Html html={b.html} className={`min-w-0 flex-1 ${PASSAGE_HTML}`} />
          </div>
        ))
      : group.passageHtml && <Html html={group.passageHtml} className={PASSAGE_HTML} />
    return (
      <section className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-5 md:p-6">
        {label && <p className="text-xs font-extrabold uppercase tracking-wide text-brand-strong">{label}</p>}
        {group.title && !(label && NUMBER_ONLY.test(group.title.trim())) && <h2 className="text-2xl font-black text-ink">{group.title}</h2>}
        {onMarks && group.passageHtml ? <MarkedPassage marks={marks} onMarks={onMarks} html={group.passageHtml}>{body}</MarkedPassage> : body}
      </section>
    )
  }
  return (
    <section className="flex flex-col gap-2 rounded-md bg-subtle p-4">
      <h2 className="text-xs font-extrabold uppercase tracking-wide text-brand-strong">{group.title ?? 'Đoạn đọc dùng chung'}</h2>
      {/* passageHtml do máy chủ đã làm sạch */}
      {group.passageHtml && <div className={PASSAGE_HTML} dangerouslySetInnerHTML={{ __html: group.passageHtml }} />}
    </section>
  )
}
