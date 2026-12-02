import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../lib/api'
import { makeQueryClient } from '../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../testUtils'
import { PracticeSetsSection } from './PracticeSetsSection'
import type { PracticeSetCard } from './types'

const card = (id: number, over: Partial<PracticeSetCard> = {}): PracticeSetCard => ({
  id, title: `Đề ${id}`, description: 'Mô tả', skill: 'GRAMMAR', level: null, thumbnailUrl: null, questionCount: 12, isTrial: false, mode: 'PRACTICE',
  timeLimitSec: null, locked: false, topics: [], my: { attempts: 0, bestPercent: null, openAttemptId: null }, ...over,
})
const URL = '/api/me/courses/1/practice-sets'

function renderSection() {
  const router = createMemoryRouter(
    [
      { path: '/', element: <PracticeSetsSection courseId={1} slug="ielts" /> },
      { path: '/bai-tap/:bankId', element: <p>Màn làm bài</p> },
      { path: '/khoa-hoc/:slug', element: <p>Trang khóa</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('Đề luyện tập của học viên', () => {
  test('khóa chưa có đề thì báo trống', async () => {
    mockApi({ [URL]: () => json(200, []) })
    renderSection()
    expect(await screen.findByText('Chưa có đề luyện tập cho khóa này.')).toBeInTheDocument()
  })

  test('liệt kê, trạng thái, giờ làm bài và chỉ hiện tab kỹ năng có đề', async () => {
    mockApi({
      [URL]: () =>
        json(200, [
          card(1, { timeLimitSec: 900 }),
          card(2, { skill: 'LISTENING', my: { attempts: 2, bestPercent: 80, openAttemptId: null }, isTrial: true }),
        ]),
    })
    renderSection()
    expect(await screen.findByText('12 câu · 15 phút')).toBeInTheDocument()
    expect(screen.getByText('Chưa làm')).toBeInTheDocument()
    expect(screen.getByText('Đã làm 2 lần · đúng 80%')).toBeInTheDocument()
    expect(screen.getByText('Học thử')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Làm lại' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Nghe' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Viết' })).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Nghe' }))
    expect(screen.queryByText('Đề 1')).toBeNull()
    expect(screen.getByText('Đề 2')).toBeInTheDocument()
  })

  test('lọc chủ đề: giữ đề của chủ đề đó và đề không gắn chủ đề', async () => {
    mockApi({
      [URL]: () => json(200, [card(1, { topics: [{ id: 5, title: 'Chào hỏi' }] }), card(2, { topics: [{ id: 6, title: 'Du lịch' }] }), card(3)]),
    })
    renderSection()
    await screen.findByText('Đề 1')
    await userEvent.selectOptions(screen.getByLabelText('Chủ đề'), '5')
    expect(screen.getByText('Đề 1')).toBeInTheDocument()
    expect(screen.getByText('Đề 3')).toBeInTheDocument()
    expect(screen.queryByText('Đề 2')).toBeNull()
  })

  test('đề khóa dẫn tới trang khóa, không có nút bắt đầu', async () => {
    mockApi({ [URL]: () => json(200, [card(1, { locked: true })]) })
    const router = renderSection()
    await userEvent.click(await screen.findByRole('link', { name: 'Trả phí · Mở khóa' }))
    expect(router.state.location.pathname).toBe('/khoa-hoc/ielts')
  })

  test('Bắt đầu gửi courseId rồi vào màn làm bài', async () => {
    let body: unknown
    mockApi({
      [URL]: () => json(200, [card(7)]),
      '/api/banks/7/attempts': (b) => {
        body = b
        return json(201, { id: 90, bankId: 7, startedAt: 'x', timeLimitSec: null })
      },
    })
    const router = renderSection()
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Màn làm bài')).toBeInTheDocument()
    expect(body).toEqual({ courseId: 1 })
    expect(router.state.location.pathname).toBe('/bai-tap/7')
  })

  test('Làm tiếp không tạo lượt mới', async () => {
    const calls = mockApi({ [URL]: () => json(200, [card(7, { my: { attempts: 1, bestPercent: null, openAttemptId: 33 } })]) })
    renderSection()
    await userEvent.click(await screen.findByRole('button', { name: 'Làm tiếp' }))
    expect(await screen.findByText('Màn làm bài')).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/attempts'))).toBe(false)
  })

  test('lỗi 409 hiện thông điệp của backend và ở lại trang', async () => {
    mockApi({ [URL]: () => json(200, [card(7)]), '/api/banks/7/attempts': () => apiError(409, 'Đề chưa được xuất bản.') })
    renderSection()
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Đề chưa được xuất bản.')
    expect(screen.queryByText('Màn làm bài')).toBeNull()
  })
})
