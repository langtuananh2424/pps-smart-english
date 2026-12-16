// D-219: bài có gì dùng chung thì tích cái đó, form chỉ hiện ô của mục đã tích.
export type SharedKind = 'passage' | 'audio' | 'video' | 'layout'

export const SHARED_LABEL: Record<SharedKind, string> = {
  passage: 'Bài đọc',
  audio: 'Audio',
  video: 'Video',
  layout: 'Hộp từ, bảng, sơ đồ',
}

interface Props {
  legend: string
  kinds: SharedKind[]
  value: ReadonlySet<SharedKind>
  busy: ReadonlySet<SharedKind> // đang tải tệp: khóa để tệp không gắn vào mục đã bỏ tích
  onToggle: (k: SharedKind) => void
}

export function SharedPicker({ legend, kinds, value, busy, onToggle }: Props) {
  return (
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-1.5 text-sm font-extrabold text-ink">{legend}</legend>
      <div className="flex flex-wrap gap-2">
        {kinds.map((k) => (
          <label
            key={k}
            className={`inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-[8px] border px-3 text-[14px] font-bold focus-within:outline-2 focus-within:outline-offset-1 focus-within:outline-brand ${value.has(k) ? 'border-brand bg-subtle text-brand-strong' : 'border-line bg-surface text-ink hover:bg-page'}`}
          >
            <input type="checkbox" className="size-4 accent-brand-strong" checked={value.has(k)} disabled={busy.has(k)} onChange={() => onToggle(k)} />
            {SHARED_LABEL[k]}
          </label>
        ))}
      </div>
    </fieldset>
  )
}
