import { useState } from 'react'
import { SetCover } from '../../../exercises/practiceSets/SetCover'
import type { PracticeSkill } from '../../../exercises/practiceSets/skills'
import { uploadImage } from '../questions/upload'
import { pillOutline, writeMessage } from '../ui'

export interface Cover { assetId: number | null; url: string | null }
const MAX = 2 * 1024 * 1024

// Ảnh bìa: tải lên qua uploadImage; "Gỡ ảnh" chỉ đổi state, form gửi clearThumbnail khi lưu.
export function CoverField({ skill, value, onChange }: { skill: PracticeSkill; value: Cover; onChange: (c: Cover) => void }) {
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState('')
  const pick = async (f?: File) => {
    if (!f) return
    setErr('')
    if (f.size > MAX) return setErr('Ảnh tối đa 2 MB.')
    setBusy(true)
    try {
      const img = await uploadImage(f)
      onChange({ assetId: img.id, url: img.url })
    } catch (e) {
      setErr(e instanceof Error ? e.message : writeMessage(e))
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className="flex flex-col gap-2">
      <span className="text-sm font-extrabold text-ink">Ảnh bìa</span>
      <div className="flex flex-wrap items-center gap-4">
        <SetCover skill={skill} url={value.url} className="max-w-48" />
        <div className="flex flex-col gap-2">
          <label className={`${pillOutline} cursor-pointer ${busy ? 'pointer-events-none opacity-60' : ''}`}>
            {busy ? 'Đang tải...' : 'Tải ảnh lên'}
            <input type="file" accept="image/jpeg,image/png,image/gif" className="sr-only" onChange={(e) => { void pick(e.target.files?.[0]); e.target.value = '' }} />
          </label>
          {value.url && (
            <button type="button" onClick={() => onChange({ assetId: null, url: null })} className="text-left text-sm font-extrabold text-danger-fg hover:underline">
              Gỡ ảnh
            </button>
          )}
        </div>
      </div>
      <p className="text-sm font-semibold text-ink-secondary">Ảnh ngang 16:9, tối đa 2 MB. Bỏ trống thì dùng ảnh mặc định theo kỹ năng.</p>
      {err && <p role="alert" className="text-sm font-bold text-danger-fg">{err}</p>}
    </div>
  )
}
