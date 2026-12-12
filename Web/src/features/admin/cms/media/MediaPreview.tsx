import { Button } from '../../../../components/staff'
import type { LibraryItem } from './api'
import { KIND_LABEL, youtubeThumb, youtubeWatch } from './format'

export function Thumb({ m }: { m: LibraryItem }) {
  const cls = 'h-12 w-16 rounded object-cover bg-muted'
  if (m.kind === 'IMAGE' && m.url) return <img src={m.url} alt="" className={cls} loading="lazy" />
  if (m.kind === 'YOUTUBE' && m.youtubeId) return <img src={youtubeThumb(m.youtubeId)} alt="" className={cls} loading="lazy" />
  return <span className={`${cls} flex items-center justify-center text-xs font-bold text-ink-secondary`}>{KIND_LABEL[m.kind]}</span>
}

// Xem trước đầy đủ một media đã chọn.
export function MediaPreview({ m, onClose }: { m: LibraryItem; onClose: () => void }) {
  const title = m.originalName ?? m.code
  return (
    <section aria-label={`Xem trước ${m.code}`} className="flex flex-col gap-3 rounded-lg border border-line-brand bg-white p-4">
      <div className="flex items-center justify-between gap-2">
        <h2 className="min-w-0 break-words font-extrabold">
          {m.code} · {title}
        </h2>
        <Button variant="ghost" onClick={onClose}>
          Đóng
        </Button>
      </div>
      {m.kind === 'IMAGE' && m.url && <img src={m.url} alt={title} className="max-h-96 max-w-full self-start rounded" />}
      {m.kind === 'AUDIO' && m.url && <audio controls src={m.url} className="w-full max-w-xl" />}
      {m.kind === 'VIDEO' && m.url && <video controls src={m.url} className="max-h-96 max-w-full self-start rounded" />}
      {m.kind === 'YOUTUBE' && m.youtubeId && (
        <a href={youtubeWatch(m.youtubeId)} target="_blank" rel="noreferrer noopener" className="flex flex-col gap-2 self-start font-bold text-brand-strong hover:underline">
          <img src={youtubeThumb(m.youtubeId)} alt={title} className="w-80 rounded" />
          Mở trên YouTube
        </a>
      )}
      {m.sourceUrl && m.kind !== 'YOUTUBE' && <p className="break-all text-xs text-ink-secondary">Tải về từ: {m.sourceUrl}</p>}
    </section>
  )
}
