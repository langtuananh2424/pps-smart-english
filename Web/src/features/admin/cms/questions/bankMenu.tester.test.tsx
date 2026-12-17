import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json, mockApi } from '../../../../testUtils'
import { bankRoutes } from './routes'

// #122 (D-194): Xuất bản bộ câu hỏi chuyển vào menu ⋯. Trước đây nút bị khóa khi lệnh đang chạy (toggle.isPending).
const C = '/api/admin/cms'
const bank = { id: 5, topicId: 2, lessonId: null, title: 'Bộ A', isTrial: false, status: 'DRAFT', questionCount: 2, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }
const tree = { course: { id: 1, title: 'IELTS' }, levels: [{ level: { id: 1, title: 'Level 1' }, topics: [{ topic: { id: 2, title: 'Topic X' }, lessons: [] }] }] }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('Xuất bản bộ câu hỏi chọn hai lần khi lệnh đầu còn chạy chỉ gửi một POST', async () => {
  const posts: string[] = []
  mockApi({
    [`${C}/courses?limit=100`]: () => json(200, { data: [{ id: 1, title: 'IELTS' }], nextCursor: null }),
    [`${C}/courses/1`]: () => json(200, tree),
    [`${C}/banks?courseId=1&topicId=2&limit=20&page=1`]: () => json(200, { data: [{ ...bank, courseId: 1, courseTitle: 'IELTS', topicId: 2, topicTitle: 'Topic X', updatedAt: null }], nextCursor: null }),
    [`${C}/banks/5/publish`]: () => {
      posts.push('publish')
      return new Promise<Response>(() => {}) as unknown as Response
    },
  })
  const router = createMemoryRouter(bankRoutes.map((r) => ({ ...r, path: `/${r.path}` })), { initialEntries: ['/ngan-hang?course=1&topic=2'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  const user = userEvent.setup()
  await screen.findByText('Bộ A')
  for (let i = 0; i < 2; i++) {
    await user.click(screen.getByRole('button', { name: 'Thao tác bộ Bộ A' }))
    await user.click(screen.getByRole('menuitem', { name: 'Xuất bản' }))
  }
  await waitFor(() => expect(posts.length).toBeGreaterThan(0))
  await new Promise((r) => setTimeout(r, 20))
  expect(posts).toHaveLength(1)
})
