// Đánh dấu bài đọc (D-264): vị trí tính theo chữ của toàn bài, không phụ thuộc thẻ HTML.
export type Span = [start: number, end: number]
export type MarkKind = 'hl' | 'ul' // tô vàng, gạch chân
export type Marks = Record<MarkKind, Span[]>

export const NO_MARKS: Marks = { hl: [], ul: [] }
export const HOST = '[data-passage]' // phần chữ của bài; nhãn, tiêu đề, chữ cái đoạn nằm ngoài
const STYLE: Record<MarkKind, string> = {
  hl: 'bg-[#ffe680] text-[#1f2433]', // chữ luôn đậm để đọc được cả ở giao diện tối
  ul: 'underline decoration-brand-strong decoration-2 underline-offset-4',
}

const cut = (spans: Span[], [s, e]: Span): Span[] =>
  spans.flatMap(([a, b]): Span[] => (b <= s || a >= e ? [[a, b]] : [...(a < s ? [[a, s] as Span] : []), ...(b > e ? [[e, b] as Span] : [])]))

const join = (spans: Span[]): Span[] =>
  [...spans].sort((x, y) => x[0] - y[0]).reduce<Span[]>((out, [a, b]) => {
    const last = out.at(-1)
    if (last && a <= last[1]) last[1] = Math.max(last[1], b)
    else out.push([a, b])
    return out
  }, [])

export const covers = (spans: Span[], [s, e]: Span) => spans.some(([a, b]) => a <= s && b >= e)
export const touches = (m: Marks, [s, e]: Span) => [...m.hl, ...m.ul].some(([a, b]) => a < e && b > s)
export const toggleMark = (m: Marks, kind: MarkKind, span: Span): Marks => ({ ...m, [kind]: covers(m[kind], span) ? cut(m[kind], span) : join([...m[kind], span]) })
export const eraseMarks = (m: Marks, span: Span): Marks => ({ hl: cut(m.hl, span), ul: cut(m.ul, span) })
export const hasMarks = (m: Marks) => m.hl.length + m.ul.length > 0

// Dữ liệu đọc từ bộ nhớ máy có thể hỏng: chỉ nhận đúng dạng.
export function parseMarks(raw: unknown): Marks {
  const spans = (v: unknown) =>
    Array.isArray(v) ? v.filter((x): x is Span => Array.isArray(x) && x.length === 2 && x.every(Number.isInteger) && x[0] >= 0 && x[1] > x[0]) : []
  const m = (raw ?? {}) as Partial<Marks>
  return { hl: join(spans(m.hl)), ul: join(spans(m.ul)) }
}

export const parseMarkMap = (raw: unknown): Record<string, Marks> =>
  raw && typeof raw === 'object' ? Object.fromEntries(Object.entries(raw).map(([k, v]) => [k, parseMarks(v)])) : {}

function* texts(root: Element): Generator<{ node: Text; from: number }> {
  let from = 0
  for (const host of root.querySelectorAll(HOST)) {
    const walker = document.createTreeWalker(host, NodeFilter.SHOW_TEXT)
    for (let n = walker.nextNode() as Text | null; n; n = walker.nextNode() as Text | null) {
      yield { node: n, from }
      from += n.data.length
    }
  }
}

// Vùng chữ người dùng bôi đen, bỏ khoảng trắng hai đầu; null khi không chạm chữ nào của bài.
export function spanOf(root: Element, range: Range): Span | null {
  let start = -1
  let end = -1
  for (const { node, from } of texts(root)) {
    if (!range.intersectsNode(node)) continue
    const a = node === range.startContainer ? range.startOffset : 0
    const b = node === range.endContainer ? range.endOffset : node.data.length
    const picked = node.data.slice(a, b)
    if (!picked.trim()) continue
    if (start < 0) start = from + a + picked.length - picked.trimStart().length
    end = from + a + picked.trimEnd().length
  }
  return start < 0 ? null : [start, end]
}

// Cả đoạn đánh dấu tại một chữ, để bỏ hoặc đổi kiểu khi bấm vào.
export function spanAt(m: Marks, at: number): Span | null {
  const hit = [...m.hl, ...m.ul].filter(([a, b]) => a <= at && at < b)
  return hit.length ? [Math.min(...hit.map((x) => x[0])), Math.max(...hit.map((x) => x[1]))] : null
}

// Vẽ lại toàn bộ: gỡ thẻ mark cũ rồi bọc lại từng mẩu chữ.
export function paint(root: Element, m: Marks) {
  root.querySelectorAll('mark[data-mark]').forEach((el) => el.replaceWith(...el.childNodes))
  root.querySelectorAll(HOST).forEach((h) => h.normalize())
  const edges = [...m.hl, ...m.ul].flat()
  for (const { node, from } of [...texts(root)]) {
    const to = from + node.data.length
    const points = [...new Set([from, ...edges.filter((x) => x > from && x < to), to])].sort((x, y) => x - y)
    for (let i = points.length - 2; i >= 0; i--) {
      const piece: Span = [points[i], points[i + 1]]
      const kinds = (['hl', 'ul'] as const).filter((k) => covers(m[k], piece))
      if (!kinds.length) continue
      const part = points[i] > from ? node.splitText(points[i] - from) : node
      if (part.data.length > piece[1] - piece[0]) part.splitText(piece[1] - piece[0])
      if (!part.data.trim()) continue // khoảng trắng giữa các khối, ô bảng
      const mark = document.createElement('mark')
      mark.dataset.mark = String(piece[0])
      mark.className = `cursor-pointer rounded-[3px] ${kinds.includes('hl') ? '' : 'bg-transparent text-inherit '}${kinds.map((k) => STYLE[k]).join(' ')}`
      part.replaceWith(mark)
      mark.append(part)
    }
  }
}
