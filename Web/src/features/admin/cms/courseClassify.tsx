import { labelClass, Select } from '../../../components/staff'
import { PRACTICE_SKILLS } from '../../exercises/practiceSets/skills'
import type { CourseCategory } from './api'

// D-228: danh mục khóa; D-247: kỹ năng khóa tập trung luyện. Dùng chung cho trang tạo khóa và cấu hình khóa.
export function CategorySelect({ categories, value, onChange }: { categories: CourseCategory[]; value: string; onChange: (v: string) => void }) {
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor="categoryId" className={labelClass}>
        Danh mục khóa
      </label>
      <Select id="categoryId" value={value} onChange={(e) => onChange(e.target.value)}>
        {categories.map((c) => (
          <option key={c.id} value={String(c.id)}>
            {c.name}
          </option>
        ))}
      </Select>
      <p className="text-xs text-ink-secondary">Học viên lọc khóa theo danh mục ở trang Khóa học.</p>
    </div>
  )
}

export function SkillChecks({ value, onChange }: { value: string[]; onChange: (v: string[]) => void }) {
  const toggle = (k: string) => onChange(value.includes(k) ? value.filter((s) => s !== k) : [...value, k])
  return (
    <fieldset className="flex flex-col gap-1.5">
      <legend className={labelClass}>Kỹ năng khóa tập trung luyện</legend>
      <div className="flex flex-wrap gap-2">
        {PRACTICE_SKILLS.map(([k, label]) => (
          <label
            key={k}
            className={`flex min-h-11 cursor-pointer items-center gap-2 rounded-[8px] border px-3 text-[13px] font-bold text-ink md:min-h-9 ${value.includes(k) ? 'border-brand-strong bg-subtle' : 'border-line-input bg-surface'}`}
          >
            <input type="checkbox" checked={value.includes(k)} onChange={() => toggle(k)} className="size-4 accent-[#c2410c]" />
            {label}
          </label>
        ))}
      </div>
      <p className="text-xs text-ink-secondary">
        Bỏ trống nếu là khóa toàn diện. Khóa có kỹ năng không làm khóa chính khi gợi ý theo band tổng, mà được gợi ý thêm cho học viên yếu kỹ năng đó.
      </p>
    </fieldset>
  )
}
