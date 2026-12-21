import { useNavigate } from 'react-router'
import { PageHeader } from '../../components/staff'
import { ClassForm } from './ClassForm'
import { classPath, GV } from './ui'

// FR-CLS-01, Figma gv-edit: tạo lớp (chọn khóa có lớp). Sửa lớp mở thành hộp thoại ở trang chi tiết.
export function ClassCreatePage() {
  const nav = useNavigate()
  return (
    <div className="flex flex-col gap-4">
      <PageHeader breadcrumb={[{ label: 'Lớp học', to: `${GV}/lop` }, { label: 'Tạo lớp' }]} title="Tạo lớp" subtitle="Chỉ chọn khóa có lớp" />
      <ClassForm onSaved={(c) => nav(classPath(c.id))} onCancel={() => nav(`${GV}/lop`)} />
    </div>
  )
}
