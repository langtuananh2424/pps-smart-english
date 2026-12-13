import { Link } from 'react-router'
import { Icon } from '../../../components/Icon'
import { PageHeader, staffIcon } from '../../../components/staff'

const links = [
  { to: '/quan-tri/cms/khoa-hoc', label: 'Khóa học', desc: 'Soạn khóa học, cấp độ, chủ đề, bài giảng video và lộ trình học tuần tự.' },
  { to: '/quan-tri/cms/ngan-hang', label: 'Ngân hàng câu hỏi', desc: 'Tạo câu hỏi theo kỹ năng, nhóm bài đọc/nghe và nhập dữ liệu hàng loạt.' },
  { to: '/quan-tri/cms/de-thi', label: 'Đề thi và bảng quy đổi', desc: 'Cấu hình đề đầu vào, đề cuối khóa, ngưỡng mở khóa và bảng quy đổi Band.' },
  { to: '/quan-tri/cms/luyen-tap', label: 'Luyện tập', desc: 'Tạo đề luyện theo kỹ năng, gắn nhiều khóa, độc lập với bài tập của bài giảng.' },
  { to: '/quan-tri/cms/hoi-dap-goi-y', label: 'Bộ Q&A gợi ý khóa', desc: 'Sửa chữ 4 câu hỏi, nhãn và thứ tự lựa chọn, bảng quy đổi trình độ tự chọn sang band.' },
]

// Trang chủ CMS: lối vào khóa học, ngân hàng câu hỏi, đề thi (thanh tab đã có cùng lối vào; đây là bản rút gọn).
export function CmsHome() {
  return (
    <div className="flex flex-col gap-4">
      <PageHeader title="CMS" subtitle="Quản lý nội dung học tập, ngân hàng câu hỏi và đề thi." />
      <ul className="overflow-hidden rounded-[12px] border border-line bg-surface">
        {links.map((l) => (
          <li key={l.to} className="border-t border-line first:border-t-0">
            <Link to={l.to} className="flex min-h-11 items-center gap-3 px-4 py-2 hover:bg-page focus-visible:outline-2 focus-visible:outline-brand">
              <span className="min-w-0 flex-1">
                <span className="block text-[14px] font-bold text-ink">{l.label}</span>
                <span className="block text-[13px] text-ink-secondary">{l.desc}</span>
              </span>
              <Icon src={staffIcon.chevronRight} size={16} className="text-ink-muted" />
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
