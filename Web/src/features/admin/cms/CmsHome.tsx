import { Link } from 'react-router'
import { PageHead } from '../ui'

const links = [
  {
    to: '/quan-tri/cms/khoa-hoc',
    label: 'Khóa học',
    badge: 'Nội dung & Bài giảng',
    desc: 'Soạn khóa học, cấp độ, chủ đề, bài giảng video và lộ trình học tuần tự.',
  },
  {
    to: '/quan-tri/cms/ngan-hang',
    label: 'Ngân hàng câu hỏi',
    badge: 'Câu hỏi & Nhập hàng loạt',
    desc: 'Tạo câu hỏi theo kỹ năng, nhóm bài đọc/nghe và nhập dữ liệu hàng loạt.',
  },
  {
    to: '/quan-tri/cms/de-thi',
    label: 'Đề thi và bảng quy đổi',
    badge: 'Kiểm tra & Band điểm',
    desc: 'Cấu hình đề đầu vào, đề cuối khóa, ngưỡng mở khóa và bảng quy đổi Band.',
  },
  {
    to: '/quan-tri/cms/luyen-tap',
    label: 'Luyện tập',
    badge: 'Đề luyện tập',
    desc: 'Tạo đề luyện theo kỹ năng, gắn nhiều khóa, độc lập với bài tập của bài giảng.',
  },
]

// Trang chủ CMS: lối vào khóa học, ngân hàng câu hỏi, đề thi.
export function CmsHome() {
  return (
    <>
      <PageHead title="CMS" sub="Quản lý nội dung học tập, ngân hàng câu hỏi và đề thi." />
      <div className="grid gap-4 md:grid-cols-3">
        {links.map((l) => (
          <Link
            key={l.to}
            to={l.to}
            className="card-interactive group flex flex-col gap-3 rounded-[20px] border-[1.5px] border-line bg-surface p-5 shadow-edge-card"
          >
            <span className="self-start rounded-full bg-brand-soft px-2.5 py-1 text-xs font-extrabold text-brand-strong">
              {l.badge}
            </span>
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-xl font-black text-ink group-hover:text-brand-strong">{l.label}</h2>
              <span aria-hidden="true" className="text-lg font-black text-brand-strong transition-transform duration-200 group-hover:translate-x-1">
                →
              </span>
            </div>
            <p className="flex-1 text-sm font-semibold leading-5 text-ink-secondary">{l.desc}</p>
          </Link>
        ))}
      </div>
    </>
  )
}
