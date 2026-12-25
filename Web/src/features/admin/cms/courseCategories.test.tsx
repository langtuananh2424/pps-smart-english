import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

// D-228: màn Danh mục khóa; D-247: danh mục và kỹ năng ở trang tạo và cấu hình khóa.
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }) }
const CATS = '/api/admin/cms/course-categories'
const cats = [
  { id: 1, name: 'Toàn diện', sortOrder: 1, courseCount: 6 },
  { id: 2, name: 'Theo kỹ năng', sortOrder: 2, courseCount: 0 },
]
const course = {
  id: 7, slug: 'nghe', title: 'Luyện Nghe', description: null, targetType: null, status: 'DRAFT', sequential: false, ielts: false,
  lessonCompletePercent: 80, examUnlockPercent: 80, examRetakes: 0, deliveryMode: 'SELF_PACED', aiPeriod: 'WEEK', aiPeriodQuota: 20,
  categoryId: 1, categoryName: 'Toàn diện', skills: ['LISTENING'],
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('danh sách danh mục; tạo mới gửi tên và thứ tự', async () => {
  const bodies: unknown[] = []
  mockApi({
    ...base,
    [CATS]: (body, init) => {
      if (init?.method === 'POST') {
        bodies.push(body)
        return json(201, { id: 3, name: 'Bổ trợ', sortOrder: 3, courseCount: 0 })
      }
      return json(200, cats)
    },
  })
  renderAt('/quan-tri/cms/danh-muc-khoa')
  expect(await screen.findByRole('heading', { name: 'Danh mục khóa' })).toBeInTheDocument()
  const table = await screen.findByRole('table', { name: 'Danh sách danh mục khóa' })
  expect(within(table).getByText('Theo kỹ năng')).toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Tạo danh mục' }))
  const dialog = screen.getByRole('dialog', { name: 'Tạo danh mục' })
  await userEvent.click(within(dialog).getByRole('button', { name: 'Lưu' }))
  expect(await within(dialog).findByText('Vui lòng nhập tên danh mục')).toBeInTheDocument()
  await userEvent.type(within(dialog).getByLabelText('Tên danh mục *'), 'Bổ trợ')
  await userEvent.type(within(dialog).getByLabelText('Thứ tự hiển thị'), '3')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(bodies).toEqual([{ name: 'Bổ trợ', sortOrder: 3 }]))
  expect(await screen.findByText('Đã lưu danh mục “Bổ trợ”.')).toBeInTheDocument()
})

test('danh mục còn khóa thì nút xóa bị khóa; danh mục trống xóa được sau khi xác nhận', async () => {
  const deleted: string[] = []
  mockApi({
    ...base,
    [CATS]: () => json(200, cats),
    [`${CATS}/2`]: (_b, init) => {
      if (init?.method === 'DELETE') deleted.push('2')
      return json(204)
    },
  })
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  renderAt('/quan-tri/cms/danh-muc-khoa')
  await screen.findByRole('table', { name: 'Danh sách danh mục khóa' })
  await userEvent.click(screen.getByRole('button', { name: 'Thao tác danh mục Toàn diện' }))
  expect(screen.getByRole('menuitem', { name: 'Xóa (còn 6 khóa)' })).toHaveAttribute('aria-disabled', 'true')

  await userEvent.click(screen.getByRole('button', { name: 'Thao tác danh mục Theo kỹ năng' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Xóa' }))
  await waitFor(() => expect(deleted).toEqual(['2']))
})

test('trang cấu hình khóa lưu danh mục và kỹ năng đã đổi', async () => {
  const patches: unknown[] = []
  mockApi({
    ...base,
    [CATS]: () => json(200, cats),
    '/api/admin/cms/courses/7': (body, init) => {
      if (init?.method === 'PATCH') {
        patches.push(body)
        return json(200, { ...course, categoryId: 2, skills: ['LISTENING', 'READING'] })
      }
      return json(200, { course, levels: [] })
    },
  })
  renderAt('/quan-tri/cms/khoa-hoc/7/cau-hinh')
  const save = await screen.findByRole('button', { name: 'Lưu danh mục và kỹ năng' })
  expect(save).toBeDisabled()
  expect(screen.getByRole('checkbox', { name: 'Nghe' })).toBeChecked()
  await userEvent.selectOptions(await screen.findByLabelText('Danh mục khóa'), '2')
  await userEvent.click(screen.getByRole('checkbox', { name: 'Đọc' }))
  await userEvent.click(save)
  await waitFor(() => expect(patches).toEqual([{ categoryId: 2, skills: ['LISTENING', 'READING'] }]))
  expect(await screen.findByText('Đã lưu danh mục và kỹ năng.')).toBeInTheDocument()
})

test('tạo khóa gửi danh mục đứng đầu khi không đổi và kỹ năng đã chọn', async () => {
  const bodies: unknown[] = []
  mockApi({
    ...base,
    [CATS]: () => json(200, cats),
    '/api/admin/cms/courses': (body) => {
      bodies.push(body)
      return json(201, { ...course, title: 'Khóa mới' })
    },
  })
  renderAt('/quan-tri/cms/khoa-hoc/moi')
  await screen.findByLabelText('Danh mục khóa')
  await userEvent.type(screen.getByLabelText('Tên khóa học *'), 'Khóa mới')
  await userEvent.type(screen.getByLabelText('Slug *'), 'khoa-moi')
  await userEvent.click(screen.getByRole('checkbox', { name: 'Viết' }))
  await userEvent.click(screen.getByRole('button', { name: 'Tạo bản nháp' }))
  await waitFor(() => expect(bodies).toHaveLength(1))
  expect(bodies[0]).toMatchObject({ slug: 'khoa-moi', title: 'Khóa mới', categoryId: 1, skills: ['WRITING'] })
})
