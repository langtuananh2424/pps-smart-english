import { useState, type FormEvent } from 'react'
import { Button, Field, Label } from '../../../../components/staff'
import { WriteError } from '../../ui'
import { addExternal, useMediaWrite, type LibraryItem } from './api'
import { isYoutubeUrl } from './format'

// D-204 Q1: link YouTube được lưu nguyên link; link ảnh/audio được máy chủ tải về một lần.
export function ExternalLinkForm({ onAdded, onCancel }: { onAdded: (m: LibraryItem) => void; onCancel: () => void }) {
  const [url, setUrl] = useState('')
  const [name, setName] = useState('')
  const [sec, setSec] = useState('')
  const add = useMediaWrite(addExternal)
  const youtube = isYoutubeUrl(url)

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!url.trim()) return
    const body = { url: url.trim(), ...(name.trim() ? { name: name.trim() } : {}), ...(youtube && sec ? { durationSec: Number(sec) } : {}) }
    add.mutate(body, { onSuccess: onAdded })
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-3 rounded-lg border border-line-brand bg-white p-4" aria-label="Thêm từ link">
      <p className="text-sm font-semibold text-ink-secondary">
        Dán link YouTube, hoặc link ảnh/audio công khai. Ảnh và audio được tải về lưu trên máy chủ một lần.
      </p>
      <div className="grid gap-3 md:grid-cols-[2fr_1fr_auto]">
        <div className="flex flex-col gap-1">
          <Label htmlFor="ext-url">Link</Label>
          <Field id="ext-url" type="url" required maxLength={2000} placeholder="https://..." value={url} onChange={(e) => setUrl(e.target.value)} />
        </div>
        <div className="flex flex-col gap-1">
          <Label htmlFor="ext-name">Tên hiển thị (không bắt buộc)</Label>
          <Field id="ext-name" maxLength={255} value={name} onChange={(e) => setName(e.target.value)} />
        </div>
        {youtube && (
          <div className="flex flex-col gap-1">
            <Label htmlFor="ext-sec">Độ dài (giây)</Label>
            <Field id="ext-sec" type="number" min={1} max={86400} className="md:w-32" value={sec} onChange={(e) => setSec(e.target.value)} />
          </div>
        )}
      </div>
      {add.isError && <WriteError error={add.error} />}
      <div className="flex gap-2">
        <Button type="submit" variant="primary" disabled={add.isPending || !url.trim()}>
          {add.isPending ? 'Đang thêm...' : 'Thêm vào thư viện'}
        </Button>
        <Button variant="secondary" onClick={onCancel}>
          Hủy
        </Button>
      </div>
    </form>
  )
}
