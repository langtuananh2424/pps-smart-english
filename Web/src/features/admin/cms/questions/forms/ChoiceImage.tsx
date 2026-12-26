import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { useRef, useState } from 'react'
import { Err, Labeled, smBtn, smInput } from '../fields'
import { uploadImage } from '../upload'
import { CropDialog } from './CropDialog'
import { POSITIONS, SIZES, type ChoiceImg } from './choiceImg'

interface Props {
  n: number // số thứ tự lựa chọn (từ 1), dùng cho nhãn
  img: ChoiceImg | null
  onChange: (img: ChoiceImg | null) => void
  // Gọi khi tải xong: cha áp lên state mới nhất, không dùng ảnh chụp lúc bắt đầu tải.
  onAsset: (assetId: string, src: string) => void
}

// D-196: khối ảnh của một lựa chọn. Thay ảnh/cắt ảnh chỉ đổi data-asset-id, giữ mô tả, cỡ, vị trí.
export function ChoiceImage({ n, img, onChange, onAsset }: Props) {
  const file = useRef<HTMLInputElement>(null)
  const [error, setError] = useState('')
  const [cropping, setCropping] = useState(false)

  const upload = async (f: File) => {
    const up = await uploadImage(f)
    onAsset(String(up.id), up.url)
  }
  const pick = async (f?: File) => {
    if (!f) return
    setError('')
    try {
      await upload(f)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Tải ảnh thất bại.')
    }
  }
  const set = (p: Partial<ChoiceImg>) => img && onChange({ ...img, ...p })

  return (
    <div className="flex flex-col gap-2">
      <input ref={file} type="file" hidden accept="image/jpeg,image/png,image/webp,image/gif" aria-label={`Tệp ảnh lựa chọn ${n}`} onChange={(e) => { void pick(e.target.files?.[0]); e.target.value = '' }} />
      {!img ? (
        <button type="button" className={`${smBtn} self-start`} onClick={() => file.current?.click()}>
          Thêm ảnh
        </button>
      ) : (
        <div className="flex flex-col gap-2 rounded-sm bg-subtle p-2">
          <div className="flex gap-3">
            <img src={img.src} alt={img.alt} className="aspect-[4/3] w-28 shrink-0 rounded-sm object-cover" />
            <div className="grid min-w-0 flex-1 gap-2 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <Labeled label="Mô tả ảnh" htmlFor={`alt-${n}`}>
                  <input id={`alt-${n}`} aria-label={`Mô tả ảnh lựa chọn ${n}`} aria-invalid={!img.alt.trim()} maxLength={250} value={img.alt} onChange={(e) => set({ alt: e.target.value })} className={smInput} />
                </Labeled>
                <Err list={img.alt.trim() ? [] : ['Ảnh cần mô tả']} />
              </div>
              <Labeled label="Cỡ" htmlFor={`size-${n}`}>
                <DropdownSelect id={`size-${n}`} aria-label={`Cỡ ảnh lựa chọn ${n}`} className={smInput} value={img.size} onChange={(e) => set({ size: e.target.value })}>
                  {SIZES.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
                </DropdownSelect>
              </Labeled>
              <Labeled label="Căn" htmlFor={`pos-${n}`}>
                <DropdownSelect id={`pos-${n}`} aria-label={`Căn ảnh lựa chọn ${n}`} className={smInput} value={img.pos} onChange={(e) => set({ pos: e.target.value })}>
                  {POSITIONS.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
                </DropdownSelect>
              </Labeled>
            </div>
          </div>
          <div className="flex flex-wrap gap-2">
            <button type="button" className={smBtn} onClick={() => file.current?.click()}>Thay ảnh</button>
            <button type="button" className={smBtn} onClick={() => setCropping(true)}>Cắt ảnh</button>
            <button type="button" className={smBtn} onClick={() => onChange(null)}>Xóa ảnh</button>
          </div>
        </div>
      )}
      {error && <p role="alert" className="text-sm font-bold text-danger-fg">{error}</p>}
      {cropping && img && (
        <CropDialog
          src={img.src}
          onCancel={() => setCropping(false)}
          onDone={async (f) => {
            await upload(f)
            setCropping(false)
          }}
        />
      )}
    </div>
  )
}
