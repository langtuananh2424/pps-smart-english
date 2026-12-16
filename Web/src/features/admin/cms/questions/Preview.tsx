import { rendererOf } from '../../../practice/questions/registry'
import { GroupPassage } from '../../../practice/GroupPassage'
import { GroupLayoutView, isHeadLayout, isInlineLayout, LayoutHead } from '../../../practice/layout'
import type { GroupLayout, Question } from '../../../practice/types'
import { layoutSlots } from './layout/layoutModel'
import { SIZE_PCT, typeLabel, type Draft, type GrammarElement, type GroupView, type Obj } from './types'

const box = 'rounded-sm border border-line bg-surface px-2.5 py-1.5 font-bold text-ink'
const Html = ({ html }: { html: string }) => <div className="font-semibold text-ink [&_table]:border [&_td]:border [&_th]:border [&_ul]:list-disc [&_ul]:pl-5" dangerouslySetInnerHTML={{ __html: html }} />

// Dùng chung với cửa sổ xem cả bài: chỉ các dạng mà renderer học viên cần lượt làm.
export function Body({ d, elements, layout }: { d: Draft; elements: GrammarElement[]; layout?: GroupLayout | null }) {
  const p: Obj = d.payload
  const list = (xs?: { id: string; text: string }[]) => xs ?? []
  switch (d.type) {
    case 'REWRITE':
      return (
        <>
          <p className={box}>{p.sentence}</p>
          <p className="text-sm font-bold text-ink-secondary">
            {[p.requiredWord && `Dùng từ: ${p.requiredWord}`, p.requiredElement && `Cấu trúc: ${elements.find((e) => e.code === p.requiredElement)?.name ?? ''}`].filter(Boolean).join(' · ')}
          </p>
          <textarea disabled aria-label="Câu trả lời" rows={2} className={`${box} w-full`} />
        </>
      )
    case 'PICK_IN_TEXT':
    case 'FIX_ERROR':
      return (
        <div className="flex flex-wrap gap-1.5">
          {(p.tokens ?? []).map((t: string, i: number) => (
            <span key={i} className={box}>
              {t}
            </span>
          ))}
        </div>
      )
    case 'ORDER':
      return (
        <div className="flex flex-wrap gap-2" aria-label="Các khối đã xáo">
          {[...list(p.units)].reverse().map((b) => (
            <span key={b.id} className={box}>
              {b.text}
            </span>
          ))}
        </div>
      )
    case 'WRITING':
      return (
        <>
          <p className="font-semibold text-ink">{p.task}</p>
          <p className="text-sm font-bold text-ink-secondary">Yêu cầu {p.requiredWords} từ · Cam chấm</p>
          <textarea disabled aria-label="Bài viết" rows={4} className={`${box} w-full`} />
        </>
      )
    case 'SPEAKING':
    case 'SPEAKING_REFLEX':
      return (
        <>
          {p.part != null && <p className="font-bold text-ink-secondary">Part {p.part}</p>}
          <p className="font-semibold text-ink">{p.prompt}</p>
          {p.cueCard && <ul className="list-disc pl-5 font-semibold text-ink">{p.cueCard.map((c: string) => <li key={c}>{c}</li>)}</ul>}
        </>
      )
    default: {
      // Dùng renderer của học viên, khóa thao tác.
      const { Component } = rendererOf(d.type)
      const choices = d.choices.map((c, i) => ({ id: i, label: c.label, content: c.contentHtml.replace(/<[^>]+>/g, ''), contentHtml: c.contentHtml }))
      return <Component question={{ id: 0, type: d.type, variant: d.variant, prompt: '', payload: p, choices }} value={undefined} onChange={() => {}} disabled layout={layout} />
    }
  }
}

// Câu GAP_FILL gắn vào chỗ trống của bố cục nhóm: hiện cả bố cục như học viên thấy, ô của câu đang soạn được viền nổi bật.
const SLOT_ANCHOR = (id: number) => `pv-slot-${id}`
function InlineSlot({ d, layout }: { d: Draft; layout: Exclude<GroupLayout, { kind: 'OPTIONS' | 'MAP' }> }) {
  const slot = String(d.payload.slot ?? '')
  if (!slot || !layoutSlots(layout as Obj).includes(slot)) {
    return <p role="status" className="text-sm font-bold text-reward-fg">Chỗ trống chưa có trong bố cục của nhóm</p>
  }
  const question: Question = { id: 0, type: d.type, variant: d.variant, prompt: '', payload: d.payload }
  return (
    <div className="[&_#pv-slot-0]:rounded-sm [&_#pv-slot-0]:ring-2 [&_#pv-slot-0]:ring-brand">
      <GroupLayoutView layout={layout} items={[{ question, n: 1, disabled: true }]} answers={{}} onChange={() => {}} anchor={SLOT_ANCHOR} />
    </div>
  )
}

// Xem trước đúng những gì học viên thấy (không có đáp án), cập nhật theo biểu mẫu.
// group: nhóm của câu; part: Phần chứa nhóm, giữ bài đọc chung khi nhóm con không có bài đọc riêng (D-182).
export function Preview({ draft, elements, group, part }: { draft: Draft; elements: GrammarElement[]; group?: GroupView; part?: GroupView }) {
  const layout = (group?.layout ?? null) as GroupLayout | null
  const inline = draft.type === 'GAP_FILL' && typeof draft.payload.slot === 'string' && isInlineLayout(layout)
  return (
    <aside aria-label="Xem trước" className="flex flex-col gap-3 rounded-lg border border-line-brand bg-subtle p-4 lg:sticky lg:top-4 lg:max-h-[calc(100vh-2rem)] lg:self-start lg:overflow-y-auto">
      <h2 className="text-lg font-black text-ink">Xem trước</h2>
      {group && <GroupPassage group={{ title: group.title, passageHtml: group.passageHtml || part?.passageHtml || null }} />}
      {isHeadLayout(layout) && <LayoutHead layout={layout} />}
      {group?.instruction && <p className="whitespace-pre-line text-sm font-semibold text-ink-secondary">{group.instruction}</p>}
      <p className="text-sm font-extrabold text-brand-strong">{typeLabel(draft.type)}</p>
      {draft.instruction && <p className="font-bold text-ink-secondary">{draft.instruction}</p>}
      {/* Câu nằm trong bố cục: học viên chỉ thấy bố cục, không thấy đề riêng của câu. */}
      {!inline && <Html html={draft.promptHtml} />}
      {draft.media.map((m) => (
        <img key={m.assetId} src={m.url} alt={m.altText} style={{ width: `${SIZE_PCT[m.displaySize] ?? 50}%` }} />
      ))}
      {inline ? (
        <InlineSlot d={draft} layout={layout as Exclude<GroupLayout, { kind: 'OPTIONS' | 'MAP' }>} />
      ) : (
        <Body d={draft} elements={elements} layout={layout} />
      )}
    </aside>
  )
}
