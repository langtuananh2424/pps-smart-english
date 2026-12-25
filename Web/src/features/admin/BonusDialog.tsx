import { useState } from 'react'
import { Button, Field, Label, Select, Textarea } from '../../components/staff'
import { AdminDialog, confirmDiscard } from './AdminDialog'
import { commerceWrites, useCommerceWrite, type AdminProduct, type LevelOption } from './commerceApi'
import { WriteError } from './ui'

type Kind = '' | 'INCLUDED' | 'CHOICE'

// FR-COM-08: cài khóa mở sẵn, khóa cho chọn và số khóa được chọn của một gói khóa học.
export function BonusDialog({ product, levels, onClose, onSaved }: { product: AdminProduct; levels: LevelOption[]; onClose: () => void; onSaved: (p: AdminProduct) => void }) {
  const write = useCommerceWrite<AdminProduct>()
  const main = levels.find((l) => l.levelId === product.levelIds[0])?.courseId
  // Khóa có lớp và khóa chính không được mở kèm.
  const courses = [...new Map(levels.filter((l) => l.courseId !== main && l.deliveryMode !== 'CLASS_BASED').map((l) => [l.courseId, l])).values()]
  const initial: Record<number, Kind> = {}
  product.includedCourseIds?.forEach((id) => (initial[id] = 'INCLUDED'))
  product.choiceCourseIds?.forEach((id) => (initial[id] = 'CHOICE'))
  const [kinds, setKinds] = useState(initial)
  const [max, setMax] = useState(String(product.choiceMax || 1))
  const [reason, setReason] = useState('')
  const [error, setError] = useState('')
  const [dirty, setDirty] = useState(false)
  const of = (kind: Kind) => Object.keys(kinds).map(Number).filter((id) => kinds[id] === kind)
  const choices = of('CHOICE')

  const submit = () => {
    const choiceMax = choices.length ? Number(max) : 0
    if (choices.length && !(Number.isInteger(choiceMax) && choiceMax >= 1 && choiceMax <= choices.length)) return setError(`Số khóa được chọn từ 1 đến ${choices.length}`)
    if (!reason.trim()) return setError('Vui lòng nhập lý do thay đổi')
    setError('')
    write.mutate(() => commerceWrites.setBonus(product.id, { includedCourseIds: of('INCLUDED'), choiceCourseIds: choices, choiceMax }, reason.trim()), { onSuccess: onSaved })
  }
  const close = () => confirmDiscard(dirty) && onClose()

  return (
    <AdminDialog title="Khóa mở kèm" subtitle={product.name} onClose={close} busy={write.isPending} wide>
      <form noValidate onSubmit={(e) => (e.preventDefault(), submit())} onChange={() => setDirty(true)} className="flex flex-col gap-4">
        {courses.length === 0 && <p className="text-[13px] text-ink-secondary">Chưa có khóa tự học nào khác.</p>}
        {courses.map((c) => (
          <div key={c.courseId} className="flex flex-wrap items-center justify-between gap-2">
            <Label htmlFor={`bonus-${c.courseId}`}>
              {c.courseTitle}
              {c.courseStatus !== 'PUBLISHED' && ' (chưa xuất bản)'}
            </Label>
            <Select id={`bonus-${c.courseId}`} value={kinds[c.courseId] ?? ''} onChange={(e) => setKinds({ ...kinds, [c.courseId]: e.target.value as Kind })} className="w-full sm:w-44">
              <option value="">Không</option>
              <option value="INCLUDED">Mở sẵn</option>
              <option value="CHOICE">Cho chọn</option>
            </Select>
          </div>
        ))}
        {choices.length > 0 && (
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="bonus-max">Số khóa được chọn</Label>
            <Field id="bonus-max" inputMode="numeric" value={max} onChange={(e) => setMax(e.target.value)} />
          </div>
        )}
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="bonus-reason">Lý do · Bắt buộc</Label>
          <Textarea id="bonus-reason" rows={2} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          <p className="text-xs font-semibold text-ink-secondary">Đơn đã tạo giữ danh sách cũ.</p>
        </div>
        {error && <p role="alert" className="text-sm font-bold text-danger">{error}</p>}
        {write.error != null && <WriteError error={write.error} />}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={close} disabled={write.isPending}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={write.isPending}>
            {write.isPending ? 'Đang lưu…' : 'Lưu thay đổi'}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
