import { useRef, useState } from 'react'
import { Textarea } from '../../../../../components/staff'
import { Labeled, smBtn, smInput } from '../fields'
import { ClipMarkPlayer, type MarkPlayerApi } from './ClipMarkPlayer'
import type { EditorProps } from './props'

// "1:30.5" hoặc "90.5" → giây, làm tròn 0,1 giây; sai dạng thì null.
export function parseMark(s: string): number | null {
  const m = /^(?:(\d+):)?(\d+(?:[.,]\d+)?)$/.exec(s.trim())
  if (!m) return null
  const sec = Number(m[2].replace(',', '.'))
  if (m[1] !== undefined && sec >= 60) return null
  return Math.round(((m[1] ? Number(m[1]) * 60 : 0) + sec) * 10) / 10
}
export const fmtMark = (sec: number) => {
  const m = Math.floor(sec / 60)
  const s = Math.round((sec - m * 60) * 10) / 10
  return `${m}:${s < 10 ? '0' : ''}${s.toFixed(1)}`
}

// D-247: một câu của Clip phản xạ là một mốc dừng trong video của bài, đặt ngay trước câu hỏi kế tiếp (khoảng lặng có sẵn trong video
// không chính xác nên người soạn chỉnh). Câu trả lời mẫu và gợi ý là tùy chọn.
export function ReflexClipEditor({ draft, patch, group }: EditorProps) {
  const p = draft.payload
  const player = useRef<MarkPlayerApi>(null)
  const [mark, setMark] = useState(typeof p.at === 'number' ? fmtMark(p.at) : '')
  const set = (o: Record<string, unknown>) => {
    const next = { ...p, ...o }
    for (const k of ['maxSeconds', 'sampleAnswer', 'hint']) if (next[k] === '' || next[k] == null) delete next[k]
    patch({ payload: next })
  }
  const setAt = (text: string) => {
    setMark(text)
    const s = parseMark(text)
    const { at: _drop, ...rest } = p
    patch({ payload: s === null ? rest : { ...p, at: s } })
  }
  const here = () => {
    const t = player.current?.now()
    if (t != null) setAt(fmtMark(Math.round(t * 10) / 10))
  }
  const bad = mark !== '' && parseMark(mark) === null
  const hasVideo = !!group && (!!group.videoUrl || !!group.videoYoutubeId)
  return (
    <div className="flex flex-col gap-3">
      {hasVideo ? (
        <ClipMarkPlayer group={group!} apiRef={player} />
      ) : (
        <p className="text-sm font-semibold text-ink-secondary">Chọn bài (Ex.) có video ở trên để xem video và đặt mốc tại chỗ đang phát.</p>
      )}
      <Labeled label="Mốc dừng (phút:giây, lẻ tới 0,1 giây)" htmlFor="rc-at" hint={bad ? 'Nhập dạng 1:30.5 hoặc số giây' : 'Đặt ngay trước câu hỏi kế tiếp; học viên tự bấm ghi âm khi video dừng.'}>
        <div className="flex flex-wrap items-center gap-2">
          <input id="rc-at" value={mark} inputMode="decimal" placeholder="0:45.0" className={smInput} onChange={(e) => setAt(e.target.value)} />
          {hasVideo && <button type="button" className={smBtn} onClick={here}>Đặt mốc tại đây</button>}
          {hasVideo && typeof p.at === 'number' && <button type="button" className={smBtn} onClick={() => player.current?.previewTo(p.at)}>Xem thử 3 giây trước mốc</button>}
        </div>
      </Labeled>
      <Labeled label="Câu hỏi trong video (tối đa 300 ký tự)" htmlFor="rc-prompt">
        <Textarea id="rc-prompt" rows={2} maxLength={300} value={p.prompt ?? ''} onChange={(e) => set({ prompt: e.target.value })} />
      </Labeled>
      <Labeled label="Câu trả lời mẫu (tùy chọn, tối đa 500 ký tự)" htmlFor="rc-sample" hint="Cam dùng để chấm sát hơn; học viên không thấy.">
        <Textarea id="rc-sample" rows={2} maxLength={500} value={p.sampleAnswer ?? ''} onChange={(e) => set({ sampleAnswer: e.target.value })} />
      </Labeled>
      <Labeled label="Gợi ý ý trả lời cho học viên (tùy chọn, tối đa 300 ký tự)" htmlFor="rc-hint">
        <Textarea id="rc-hint" rows={2} maxLength={300} value={p.hint ?? ''} onChange={(e) => set({ hint: e.target.value })} />
      </Labeled>
      <Labeled label="Thời gian nói tối đa ở bước nói theo clip (giây, 10–60, để trống = 30)" htmlFor="rc-seconds">
        <input id="rc-seconds" type="number" min={10} max={60} value={p.maxSeconds ?? ''} onChange={(e) => set({ maxSeconds: e.target.value === '' ? '' : Number(e.target.value) })} className={smInput} />
      </Labeled>
      <p className="text-sm font-semibold text-ink-secondary">Mọi câu của bộ là Clip phản xạ và thuộc cùng một bài có video. Học viên viết trả lời trước, tập nói, rồi nói theo clip.</p>
    </div>
  )
}
