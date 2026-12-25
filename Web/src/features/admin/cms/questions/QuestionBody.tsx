import type { Draft, GrammarElement, Obj } from './types'

const box = 'rounded-sm border border-line bg-surface px-2.5 py-1.5 font-bold text-ink'

// Khung chỉ đọc cho các dạng mà renderer học viên cần lượt làm (viết, nói, viết lại câu).
export function QuestionBody({ d, elements, placement }: { d: Draft; elements: GrammarElement[]; placement?: boolean }) {
  const p: Obj = d.payload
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
    case 'WRITING':
      return (
        <>
          <p className="font-semibold text-ink">{p.task}</p>
          <p className="text-sm font-bold text-ink-secondary">Yêu cầu {p.requiredWords} từ · {placement ? 'Giáo viên chấm' : 'Cam chấm'}</p>
          <textarea disabled aria-label="Bài viết" rows={4} className={`${box} w-full`} />
        </>
      )
    case 'SPEAKING':
    case 'SPEAKING_REFLEX':
    case 'REFLEX_CLIP':
      return (
        <>
          {p.part != null && <p className="font-bold text-ink-secondary">Part {p.part}</p>}
          <p className="font-semibold text-ink">{p.prompt}</p>
          {p.cueCard && <ul className="list-disc pl-5 font-semibold text-ink">{p.cueCard.map((c: string) => <li key={c}>{c}</li>)}</ul>}
        </>
      )
    default:
      return null
  }
}
