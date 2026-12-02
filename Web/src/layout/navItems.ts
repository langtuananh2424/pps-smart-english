import courses from '../assets/icons/nav-courses.svg'
import exercises from '../assets/icons/nav-exercises.svg'
import home from '../assets/icons/nav-home.svg'
import lessons from '../assets/icons/nav-lectures.svg'
import profile from '../assets/icons/nav-profile.svg'
import settings from '../assets/icons/nav-settings.svg'

export interface NavItem {
  to: string
  label: string
  /** Nhãn ngắn ở thanh tab mobile (<md) để vừa hàng ngang. */
  mobileLabel?: string
  icon: string
  /** Route con ngoài tiền tố của `to` nhưng thuộc cùng tab trên nav. */
  also?: string[]
}

export const navItems: NavItem[] = [
  { to: '/', label: 'Trang chủ', mobileLabel: 'Học', icon: home },
  { to: '/khoa-hoc', label: 'Khóa học', icon: courses, also: ['/goi-y-khoa', '/kiem-tra-dau-vao', '/thanh-toan', '/lop-cua-toi'] },
  { to: '/bai-giang', label: 'Bài giảng', icon: lessons },
  { to: '/bai-tap', label: 'Bài tập', icon: exercises, also: ['/ielts', '/viet', '/noi', '/bai-giao'] },
  { to: '/ho-so', label: 'Hồ sơ', icon: profile, also: ['/don-hang', '/chuoi-hoc', '/muc-tieu', '/vi-luot', '/lop'] },
  { to: '/cai-dat', label: 'Cài đặt', icon: settings },
]

export const inPath = (path: string, base: string) => path === base || path.startsWith(`${base}/`)
