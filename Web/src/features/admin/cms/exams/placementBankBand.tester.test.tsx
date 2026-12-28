import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../testUtils'
import type { BandRule } from './api'
import { examRoutes } from './routes'

// Tester, #268 (D-267): lưu lỗi, máy chủ giữ dữ liệu thật và nút Xuất bản khi một trong hai bảng tải lỗi.
const B = '/api/admin/cms'
const OWN = `${B}/placement/banks/3/band-rules`
const SHARED = `${B}/placement/band-rules`
const reading: BandRule = { skill: 'READING', minPercent: 0, band: 5 }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

function open({ own = [], shared = () => json(200, []), ownGet, put, status = 'DRAFT' }: {
  own?: BandRule[]
  shared?: () => Response
  ownGet?: () => Response
  put?: () => Response
  status?: string
}) {
  let saved = own
  const calls = mockApi({
    [`${B}/banks/3`]: () =>
      json(200, {
        bank: { id: 3, topicId: null, lessonId: null, title: 'Đầu vào', status, questionCount: 1, timeLimitSec: 600, mode: 'EXAM', purpose: 'PLACEMENT', placementKind: 'IELTS' },
        questions: [{ id: 1, type: 'CHOICE_ONE', prompt: 'Câu 1', skill: 'READING', sortOrder: 1 }],
        groups: [],
      }),
    [OWN]: (body, init) => {
      if (init?.method !== 'PUT') return ownGet ? ownGet() : json(200, saved)
      if (put) return put()
      saved = (body as { rules: BandRule[] }).rules
      return json(200, saved)
    },
    [SHARED]: () => shared(),
    [`${B}/placement/config`]: () => json(200, { maxRetakes: null }),
  })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={createMemoryRouter(examRoutes, { initialEntries: ['/de-thi/3'] })} />
    </QueryClientProvider>,
  )
  return calls
}
const publish = () => screen.findByRole('button', { name: 'Xuất bản' })
const save = async (u: ReturnType<typeof userEvent.setup>) => u.click(await screen.findByRole('button', { name: 'Lưu bảng quy đổi' }))

describe('lưu bảng riêng của đề đầu vào', () => {
  test('409 đề đang xuất bản: hiện lý do của máy chủ, giữ nội dung đang sửa', async () => {
    open({ own: [reading], status: 'PUBLISHED', put: () => json(409, { error: { code: 'placement_published_invalid', message: 'Thiếu bảng quy đổi band cho kỹ năng READING' } }) })
    const u = userEvent.setup()
    await u.click(await screen.findByRole('button', { name: 'Xóa dòng 1 Đọc' }))
    await save(u)
    expect(await screen.findByText('Thiếu bảng quy đổi band cho kỹ năng READING')).toBeInTheDocument()
    expect(screen.queryByLabelText('Đọc dòng 1 band')).not.toBeInTheDocument()
    expect(screen.queryByText('Đã lưu bảng quy đổi.')).not.toBeInTheDocument()
  })

  test('400: lỗi theo dòng và lỗi chung đều hiện', async () => {
    open({ own: [reading], put: () => apiError(400, 'Dữ liệu không hợp lệ', { 'rules[0].band': 'Band sai', rules: 'Tối đa 60 dòng' }) })
    await save(userEvent.setup())
    expect(await screen.findByText('Band sai')).toBeInTheDocument()
    expect(screen.getByText('Tối đa 60 dòng')).toBeInTheDocument()
  })

  test('lưu bảng vừa đổi: báo đã lưu sau khi dữ liệu được tải lại', async () => {
    const calls = open({ own: [reading] })
    const u = userEvent.setup()
    const band = await screen.findByLabelText('Đọc dòng 1 band')
    await u.clear(band)
    await u.type(band, '6')
    await save(u)
    await waitFor(() => expect(calls.filter((c) => c === OWN)).toHaveLength(3)) // GET, PUT, GET lại
    await waitFor(async () => expect(await publish()).toBeEnabled())
    expect(screen.getByLabelText('Đọc dòng 1 band')).toHaveValue(6)
    expect(screen.getByText('Đã lưu bảng quy đổi.')).toBeInTheDocument()
  })
})

describe('nút Xuất bản', () => {
  test('thiếu cả hai bảng thì chặn; lưu bảng riêng xong thì mở', async () => {
    open({})
    const u = userEvent.setup()
    expect(await screen.findByText('Thiếu bảng quy đổi band cho kỹ năng READING.')).toBeInTheDocument()
    expect(await publish()).toBeDisabled()
    await u.click(await screen.findByRole('button', { name: 'Thêm mốc Đọc' }))
    await u.type(screen.getByLabelText('Đọc dòng 1 từ %'), '0')
    await u.type(screen.getByLabelText('Đọc dòng 1 band'), '5')
    await save(u)
    await waitFor(async () => expect(await publish()).toBeEnabled())
    expect(screen.queryByText(/Thiếu bảng quy đổi band/)).not.toBeInTheDocument()
  })

  test('bảng riêng tải lỗi: khóa nút, thử lại được thì mở', async () => {
    let fail = true
    open({ shared: () => json(200, [reading]), ownGet: () => (fail ? apiError(500, 'x') : json(200, [])) })
    const retry = await screen.findByRole('button', { name: 'Thử lại' }, { timeout: 8000 }) // query tự thử lại 2 lần trước
    expect(await publish()).toBeDisabled()
    fail = false
    await userEvent.setup().click(retry)
    await waitFor(async () => expect(await publish()).toBeEnabled())
  }, 15000)

  test('bảng chung tải lỗi: khóa nút dù bảng riêng đã đủ', async () => {
    const calls = open({ own: [reading], shared: () => apiError(403, 'x') })
    await screen.findByRole('button', { name: 'Lưu bảng quy đổi' })
    await waitFor(() => expect(calls).toContain(SHARED))
    expect(await publish()).toBeDisabled()
  })

  test('bảng chung tải lỗi: không báo nhầm là thiếu bảng', async () => {
    const calls = open({ shared: () => apiError(403, 'x') })
    await screen.findByRole('button', { name: 'Lưu bảng quy đổi' })
    await waitFor(() => expect(calls).toContain(SHARED))
    expect(screen.queryByText(/Thiếu bảng quy đổi band/)).not.toBeInTheDocument()
  })
})
