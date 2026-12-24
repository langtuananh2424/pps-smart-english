import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json } from '../../../../testUtils'
import { importRoutes } from './routes'

// Tester #161: nút "Chọn file .xlsx" mới (label bọc input hidden) phải dùng được bằng bàn phím (A11Y, WCAG 2.1.1).
const BASE = '/api/admin/cms/banks/5'
beforeEach(() => {
  setAccessToken(null)
  vi.stubGlobal('fetch', async (url: string) => {
    if (url === BASE) return json(200, { bank: { id: 5, title: 'Bộ Unit 1' }, questions: [], groups: [], topicLessons: [] })
    if (url === `${BASE}/imports`) return json(200, [])
    return json(404)
  })
})
afterEach(() => vi.unstubAllGlobals())

test('chọn file Excel: Tab tới được điều khiển chọn file', async () => {
  const router = createMemoryRouter([{ path: '/quan-tri/cms', children: importRoutes }], { initialEntries: ['/quan-tri/cms/ngan-hang/5/nhap-hang-loat'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
  const input = screen.getByLabelText('Chọn file .xlsx hoặc .docx')
  let reached = false
  for (let i = 0; i < 40 && !reached; i++) {
    await userEvent.tab()
    const a = document.activeElement
    reached = a === input || (!!a && /Chọn file/.test(a.textContent ?? '') && a !== document.body)
  }
  expect(reached).toBe(true)
})
