import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// D-228: lọc theo danh mục ở trang Khóa học; D-229: khóa luyện thêm cho kỹ năng yếu.
const full = { id: 1, name: 'Toàn diện', sortOrder: 1 }
const skill = { id: 2, name: 'Theo kỹ năng', sortOrder: 2 }
const course = (slug: string, title: string, category: typeof full | null, skills: string[] = [], trial = 0) => ({
  slug, title, description: `Mô tả ${title}`, targetType: 'IELTS', bandFrom: 3, bandTo: 4, trialLessonCount: trial, priceFromVnd: 1000000,
  levelCount: 1, lessonCount: 5, category, skills,
})
const catalog = [
  course('ae1', 'Academic English 1', full),
  course('nghe', 'Luyện Nghe 4.0', skill, ['LISTENING'], 2),
  course('viet', 'Luyện Viết', skill, ['WRITING']),
  course('le', 'Khóa lẻ', null),
]
const card = (c: ReturnType<typeof course>, id: number) => ({ courseId: id, slug: c.slug, title: c.title, bandFrom: c.bandFrom, bandTo: c.bandTo, trialLessonCount: c.trialLessonCount, priceFromVnd: c.priceFromVnd })
const qa = { selfLevel: 'CO_BAN', goals: ['IELTS_CERT'], targetBand: 6, weeklyHours: 'H3_5', skills: ['WRITING'], updatedAt: 'x' }
const member = {
  '/api/catalog/courses': () => json(200, catalog),
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan' }),
  '/api/me/courses': () => json(200, []),
  '/api/me/qa': () => json(200, qa),
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

const titles = () => screen.getAllByRole('article').map((a) => within(a).getByRole('heading').textContent)

test('nút lọc danh mục theo thứ tự admin đặt; chọn một danh mục chỉ còn khóa thuộc danh mục đó', async () => {
  mockApi({ ...member, '/api/me/course-suggestions': () => json(200, { basis: 'NONE', currentBand: null, targetBand: 6, primary: null, path: [] }) })
  renderAt('/khoa-hoc')
  const group = await screen.findByRole('group', { name: 'Lọc theo danh mục' })
  expect(within(group).getAllByRole('button').map((b) => b.textContent)).toEqual(['Mọi danh mục', 'Toàn diện', 'Theo kỹ năng'])
  await screen.findByRole('heading', { name: 'Khóa lẻ' })
  expect(titles()).toHaveLength(4)

  await userEvent.click(within(group).getByRole('button', { name: 'Theo kỹ năng' }))
  expect(within(group).getByRole('button', { name: 'Theo kỹ năng' })).toHaveAttribute('aria-pressed', 'true')
  expect(titles()).toEqual(['Luyện Nghe 4.0', 'Luyện Viết'])

  await userEvent.click(within(group).getByRole('button', { name: 'Mọi danh mục' }))
  expect(titles()).toHaveLength(4)
})

test('chỉ một danh mục thì không hiện bộ lọc danh mục', async () => {
  mockApi({
    ...member,
    '/api/me/qa': () => json(204),
    '/api/catalog/courses': () => json(200, [catalog[0], course('ae2', 'AE2', full)]),
  })
  renderAt('/khoa-hoc')
  await screen.findByRole('heading', { name: 'AE2' })
  expect(screen.queryByRole('group', { name: 'Lọc theo danh mục' })).not.toBeInTheDocument()
})

test('khối gợi ý liệt kê khóa luyện thêm kèm lý do từng kỹ năng', async () => {
  const sugg = {
    basis: 'PLACEMENT', currentBand: 5, targetBand: 6, primary: card(catalog[0], 1), path: [],
    skillCourses: [
      { course: card(catalog[1], 2), comprehensive: false, needs: [{ skill: 'LISTENING', reason: 'LOW_BAND', band: 4 }] },
      { course: card(catalog[0], 9), comprehensive: true, needs: [{ skill: 'READING', reason: 'LOW_BAND', band: 3.5 }] },
      { course: card(catalog[2], 3), comprehensive: false, needs: [{ skill: 'WRITING', reason: 'WANTS_TO_IMPROVE', band: 5 }] },
    ],
  }
  mockApi({ ...member, '/api/me/course-suggestions': () => json(200, sugg) })
  renderAt('/khoa-hoc')
  const block = await screen.findByRole('region', { name: 'Gợi ý khóa học' })
  expect(await within(block).findByRole('heading', { name: 'Luyện thêm theo kỹ năng' })).toBeInTheDocument()
  expect(within(block).getByRole('link', { name: 'Luyện Nghe 4.0' })).toHaveAttribute('href', '/khoa-hoc/nghe')
  expect(within(block).getByText('Nghe của bạn ~4.0, thấp hơn band tổng')).toBeInTheDocument()
  expect(within(block).getByText('Học thử 2 bài')).toBeInTheDocument()
  expect(within(block).getByText('Đọc của bạn ~3.5, thấp hơn band tổng. Chưa có khóa luyện riêng Đọc, khóa này củng cố nền ở band 3.5')).toBeInTheDocument()
  expect(within(block).getByText('Bạn muốn cải thiện Viết')).toBeInTheDocument()
  // khóa luyện thêm cũng mang nhãn gợi ý trên lưới khóa
  const nghe = screen.getAllByRole('article').find((a) => within(a).queryByRole('heading', { name: 'Luyện Nghe 4.0' }))!
  expect(within(nghe).getByText('Phù hợp với bạn')).toBeInTheDocument()
})

test('không có khóa luyện thêm (hoặc máy chủ cũ không trả trường) thì không hiện khối', async () => {
  mockApi({ ...member, '/api/me/course-suggestions': () => json(200, { basis: 'SELF_LEVEL', currentBand: 3, targetBand: 6, primary: card(catalog[0], 1), path: [] }) })
  renderAt('/khoa-hoc')
  const block = await screen.findByRole('region', { name: 'Gợi ý khóa học' })
  await within(block).findByText('Phù hợp nhất')
  expect(within(block).queryByRole('heading', { name: 'Luyện thêm theo kỹ năng' })).not.toBeInTheDocument()
})
