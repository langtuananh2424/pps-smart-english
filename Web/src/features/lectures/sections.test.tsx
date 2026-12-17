import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { RoadmapLesson, RoadmapTopic } from '../home/types'

// Bài tập nhúng giả: chỉ cần báo "làm xong" để thử nút sang mục kế tiếp.
vi.mock('../practice/PracticePage', async () => {
  const { useState } = await import('react')
  const { UnitNextSlot } = await import('./unitNext')
  const PracticeSession = ({ bankId }: { bankId: number }) => {
    const [done, setDone] = useState(false)
    return <><button onClick={() => setDone(true)}>Nộp bộ {bankId}</button>{done && <UnitNextSlot />}</>
  }
  return { PracticePage: () => null, PracticeSession }
})

const lesson = (id: number, title: string, order: number): RoadmapLesson => ({
  id, title, type: 'VIDEO', durationSec: 600, order, completed: false, watchedSec: 0, maxPositionSec: null, lastWatchedAt: null,
})
const topic = (id: number, title: string, extra: Partial<RoadmapTopic> = {}): RoadmapTopic => ({
  id, title, skill: null, isFreeTrial: false, locked: false, completedLessons: 0, totalLessons: 0, xpEarned: 0, status: 'IN_PROGRESS', lessons: [], banks: [], ...extra,
})
const bank = (id: number, title: string) => ({ id, title, lessonId: 101, questionCount: 5 })
const L = (id: number) => ({ kind: 'LESSON' as const, id })
const B = (id: number) => ({ kind: 'BANK' as const, id })

// Unit 10: Từ vựng [Bài 1, Bộ 7, Bài 2] · Khác [Bộ 8]; unit 11: chỉ có bài tập; unit 12: không chia phần.
const roadmap = {
  levels: [{ id: 1, code: 'L1', title: 'Level 1', topics: [
    topic(10, 'Unit Từ vựng', {
      totalLessons: 2,
      lessons: [lesson(101, 'Từ mới', 1), lesson(102, 'Cụm từ', 2)],
      banks: [bank(7, 'Bộ từ mới'), bank(8, 'Bộ tổng hợp')],
      sections: [
        { id: 1, title: 'Từ vựng', skill: 'VOCABULARY', items: [L(101), B(7), L(102)] },
        { id: null, title: null, skill: null, items: [B(8)] },
      ],
    }),
    topic(11, 'Unit chỉ bài tập', { banks: [bank(9, 'Bộ độc lập')], sections: [{ id: 2, title: 'Luyện', skill: null, items: [B(9)] }] }),
    topic(12, 'Unit cũ', { totalLessons: 1, lessons: [lesson(201, 'Bài cũ', 1)], banks: [bank(20, 'Bộ cũ')] }),
  ] }],
  resume: null,
}
const member = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const myCourse = { courseId: 1, slug: 'khoa-1', title: 'IELTS', targetType: 'IELTS', status: 'ACTIVE', expiresAt: null, lastActivityAt: null, completedLessons: 0, totalLessons: 3 }
const lessonBody = (id: number, title: string, topicId = 10) => ({
  id, title, type: 'VIDEO', durationSec: 600, video: { source: 'STORAGE', url: 'https://cdn.test/v.mp4' },
  courseId: 1, courseSlug: 'khoa-1', courseTitle: 'IELTS', topicId, topicTitle: 'Unit Từ vựng', levelId: 1,
})
const progress = (id: number, completed: boolean) => ({ lessonId: id, watchedSec: 0, maxPositionSec: 0, completed, completedAt: null })
const api = (extra = {}) => ({
  ...member,
  '/api/me/courses': () => json(200, [myCourse]),
  '/api/me/courses/1/roadmap': () => json(200, roadmap),
  '/api/lessons/101': () => json(200, lessonBody(101, 'Từ mới')),
  '/api/lessons/101/progress': () => json(200, progress(101, true)),
  '/api/lessons/102': () => json(200, lessonBody(102, 'Cụm từ')),
  '/api/lessons/102/progress': () => json(200, progress(102, false)),
  '/api/lessons/201': () => json(200, lessonBody(201, 'Bài cũ', 12)),
  '/api/lessons/201/progress': () => json(200, progress(201, true)),
  ...extra,
})

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

describe('màn khóa: unit có phần học', () => {
  test('hiện tiêu đề phần, nhãn kỹ năng, mục đúng thứ tự xen kẽ; nhóm chưa xếp ghi Khác', async () => {
    mockApi(api())
    renderAt('/bai-giang/khoa/1')
    const vocab = await screen.findByRole('region', { name: 'Từ vựng' })
    expect(within(vocab).getByText('Từ vựng', { selector: 'span' })).toBeInTheDocument() // nhãn kỹ năng
    expect(within(vocab).getAllByRole('link').map((a) => a.textContent)).toEqual(['Bài 1 · Từ mới', 'Bộ từ mới', 'Bài 2 · Cụm từ'])
    expect(within(vocab).getByRole('link', { name: 'Bộ từ mới' })).toHaveAttribute('href', '/bai-giang/101?baiTap=7')
    // bộ chưa xếp phần nằm cuối, mở trong bài giảng gần nhất đứng trước
    const other = screen.getByRole('region', { name: 'Khác' })
    expect(within(other).getByRole('link', { name: 'Bộ tổng hợp' })).toHaveAttribute('href', '/bai-giang/102?baiTap=8')
    expect(screen.queryByRole('link', { name: 'Làm bài tập →' })).toBeNull()
  })

  test('đang tìm theo tên: chỉ bài giảng khớp, phần rỗng ẩn, bài tập ẩn', async () => {
    mockApi(api())
    renderAt('/bai-giang/khoa/1')
    await screen.findByRole('region', { name: 'Từ vựng' })
    await userEvent.type(screen.getByRole('searchbox', { name: 'Tìm bài giảng' }), 'cum tu')
    expect(screen.getByRole('link', { name: /Cụm từ/ })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Bộ từ mới' })).toBeNull()
    expect(screen.queryByRole('region', { name: 'Khác' })).toBeNull()
  })

  test('unit chỉ có bài tập: hiện bài tập, mở màn /bai-tap kèm ngữ cảnh unit', async () => {
    mockApi(api())
    renderAt('/bai-giang/khoa/1')
    await screen.findByRole('region', { name: 'Từ vựng' })
    await userEvent.click(screen.getByRole('button', { name: /Unit chỉ bài tập/ }))
    expect(await screen.findByRole('link', { name: 'Bộ độc lập' })).toHaveAttribute('href', '/bai-tap/9?khoa=1&unit=11')
    expect(screen.queryByText('Chưa có bài giảng.')).toBeNull()
  })

  test('unit không chia phần: giữ đường lộ trình và nút Làm bài tập gắn bài', async () => {
    mockApi(api())
    renderAt('/bai-giang/khoa/1')
    await screen.findByRole('region', { name: 'Từ vựng' })
    await userEvent.click(screen.getByRole('button', { name: /Unit cũ/ }))
    expect(await screen.findByRole('link', { name: /Bài 1 · Bài cũ/ })).toBeInTheDocument()
  })
})

describe('màn bài giảng: unit có phần học', () => {
  const finish = async () => {
    const video = await waitFor(() => {
      const v = document.querySelector('video')
      expect(v).not.toBeNull()
      return v as HTMLVideoElement
    })
    fireEvent.play(video)
    fireEvent.ended(video)
  }

  test('sidebar có tiêu đề phần; xem xong bài thì mục kế tiếp là bài tập, rồi bài giảng kế', async () => {
    mockApi(api())
    const r = renderAt('/bai-giang/101')
    const side = await screen.findByRole('complementary', { name: 'Bài trong chủ đề' })
    expect(within(side).getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['Từ vựngTừ vựng', 'Khác'])
    expect(within(side).getAllByRole('button').map((b) => b.textContent)).toEqual(expect.arrayContaining([expect.stringContaining('Bộ từ mới'), expect.stringContaining('Bộ tổng hợp')]))

    await finish()
    const card = await screen.findByRole('region', { name: 'Xem xong bài' })
    // bài đầu của phần, mục kế tiếp là Bộ 7 (không phải bộ gắn bài)
    await userEvent.click(within(card).getByRole('button', { name: /Làm bài tập Bài 1/ }))
    expect(await screen.findByRole('button', { name: 'Nộp bộ 7' })).toBeInTheDocument()
    // chưa nộp: desktop chưa có nút kế tiếp (chỉ thanh dưới mobile)
    expect(screen.getAllByRole('button', { name: 'Bài tiếp theo →' })).toHaveLength(1)
    fireEvent.click(screen.getByRole('button', { name: 'Nộp bộ 7' }))
    expect(screen.getAllByRole('button', { name: 'Bài tiếp theo →' })).toHaveLength(2)
    await userEvent.click(screen.getAllByRole('button', { name: 'Bài tiếp theo →' })[0])
    await waitFor(() => expect(r.state.location.pathname).toBe('/bai-giang/102'))
  })

  test('mobile: mục kế tiếp của bài đang xem là bài tập; không còn mục thì Hoàn tất chủ đề', async () => {
    mockApi(api())
    renderAt('/bai-giang/101')
    expect(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Làm bài tập tiếp theo →' }))
    await screen.findByRole('button', { name: 'Nộp bộ 7' })
    expect(screen.getByRole('button', { name: 'Bài tiếp theo →' })).toBeInTheDocument()
  })

  test('Bộ cuối unit: Hoàn tất chủ đề về danh sách', async () => {
    mockApi(api())
    renderAt('/bai-giang/102?baiTap=8')
    await screen.findByRole('complementary', { name: 'Bài trong chủ đề' }) // lộ trình tải xong mới biết unit chia phần
    await screen.findByRole('button', { name: 'Nộp bộ 8' })
    expect(screen.getByRole('link', { name: 'Hoàn tất chủ đề →' })).toHaveAttribute('href', '/bai-giang/khoa/1')
    fireEvent.click(screen.getByRole('button', { name: 'Nộp bộ 8' }))
    expect(screen.getAllByRole('link', { name: 'Hoàn tất chủ đề →' })).toHaveLength(2)
  })

  test('unit không chia phần: giữ hành vi cũ (bài tập gắn bài giảng)', async () => {
    mockApi(api())
    renderAt('/bai-giang/201')
    expect(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeInTheDocument()
    await finish()
    const card = await screen.findByRole('region', { name: 'Xem xong bài' })
    expect(within(card).getByRole('button', { name: /Làm bài tập Bài 1/ })).toBeInTheDocument()
  })
})
