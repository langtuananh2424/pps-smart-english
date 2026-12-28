import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../testUtils'
import type { BandRule } from './api'
import { examRoutes } from './routes'

const B = '/api/admin/cms'
const bank = { id: 3, topicId: 2, lessonId: null, title: 'Thi khóa', status: 'DRAFT', questionCount: 1, timeLimitSec: null, mode: 'EXAM', purpose: 'COURSE' }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

function setup(putRes: (body: unknown) => Response, puts: unknown[], rules: BandRule[] = [{ skill: 'READING', minPercent: 50, band: 5.5 }]) {
  mockApi({
    [`${B}/banks/3`]: () => json(200, { bank, questions: [], groups: [] }),
    [`${B}/banks/3/band-rules`]: (body, init) => {
      if (init?.method === 'PUT') {
        puts.push(body)
        return putRes(body)
      }
      return json(200, rules)
    },
    [`${B}/courses`]: () => json(200, { data: [] }),
  })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={createMemoryRouter(examRoutes, { initialEntries: ['/de-thi/3'] })} />
    </QueryClientProvider>,
  )
}

describe('bảng quy đổi band đề thi khóa', () => {
  test('thêm mốc rồi lưu thay toàn bộ bảng', async () => {
    const puts: unknown[] = []
    setup((b) => json(200, (b as { rules: unknown[] }).rules), puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Thêm mốc Nghe' }))
    await user.type(screen.getByLabelText('Nghe dòng 1 từ %'), '80')
    await user.type(screen.getByLabelText('Nghe dòng 1 band'), '7')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'LISTENING', minPercent: 80, band: 7 }, { skill: 'READING', minPercent: 50, band: 5.5 }] }])
  })

  test('thêm mốc Viết và Nói, band bước 0,5', async () => {
    const puts: unknown[] = []
    setup((b) => json(200, (b as { rules: unknown[] }).rules), puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Thêm mốc Viết' }))
    await user.type(screen.getByLabelText('Viết dòng 1 từ %'), '60')
    await user.type(screen.getByLabelText('Viết dòng 1 band'), '5.5')
    await user.click(screen.getByRole('button', { name: 'Thêm mốc Nói' }))
    await user.type(screen.getByLabelText('Nói dòng 1 từ %'), '0')
    await user.type(screen.getByLabelText('Nói dòng 1 band'), '3')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'READING', minPercent: 50, band: 5.5 }, { skill: 'WRITING', minPercent: 60, band: 5.5 }, { skill: 'SPEAKING', minPercent: 0, band: 3 }] }])
  })

  test('sửa ngưỡng và band của dòng Viết đã lưu', async () => {
    const puts: unknown[] = []
    setup((b) => json(200, (b as { rules: unknown[] }).rules), puts, [{ skill: 'WRITING', minPercent: 60, band: 5.5 }])
    const user = userEvent.setup()
    const threshold = await screen.findByLabelText('Viết dòng 1 từ %')
    const band = screen.getByLabelText('Viết dòng 1 band')
    expect(threshold).toHaveValue(60)
    expect(band).toHaveValue(5.5)
    await user.clear(threshold)
    await user.type(threshold, '67')
    await user.clear(band)
    await user.type(band, '6')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'WRITING', minPercent: 67, band: 6 }] }])
  })

  test.each([
    ['101', '5', 'Mốc % là số nguyên từ 0 đến 100.'],
    ['50.5', '5', 'Mốc % là số nguyên từ 0 đến 100.'],
    ['50', '9.5', 'Band từ 0 đến 9, bước 0,5.'],
    ['50', '5.25', 'Band từ 0 đến 9, bước 0,5.'],
  ])('mốc %s%% band %s bị chặn phía trước: %s', async (percent, bandValue, msg) => {
    const puts: unknown[] = []
    setup((b) => json(200, (b as { rules: unknown[] }).rules), puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Thêm mốc Nghe' }))
    await user.type(screen.getByLabelText('Nghe dòng 1 từ %'), percent)
    await user.type(screen.getByLabelText('Nghe dòng 1 band'), bandValue)
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    expect(await screen.findByText(msg)).toBeInTheDocument()
    expect(puts).toEqual([])
  })

  test('lỗi 400 hiện đúng ở dòng tương ứng', async () => {
    const puts: unknown[] = []
    setup(() => apiError(400, 'Dữ liệu không hợp lệ', { 'rules[0].band': 'Band quá lớn' }), puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Lưu bảng quy đổi' }))
    expect(await screen.findByText('Band quá lớn')).toBeInTheDocument()
  })

  test('xóa hết dòng rồi lưu gửi mảng rỗng', async () => {
    const puts: unknown[] = []
    setup((b) => json(200, (b as { rules: unknown[] }).rules), puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Xóa dòng 1 Đọc' }))
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [] }])
  })
})

describe('bảng quy đổi band riêng của đề đầu vào (D-267)', () => {
  const open = (placementKind: string, puts: unknown[] = []) => {
    mockApi({
      [`${B}/banks/3`]: () => json(200, { bank: { ...bank, topicId: null, purpose: 'PLACEMENT', placementKind }, questions: [], groups: [] }),
      [`${B}/placement/banks/3/band-rules`]: (body, init) => {
        if (init?.method === 'PUT') {
          puts.push(body)
          return json(200, (body as { rules: unknown[] }).rules)
        }
        return json(200, [])
      },
      [`${B}/placement/banks/3/level-rules`]: () => json(200, []),
      [`${B}/placement/band-rules`]: () => json(200, []),
      [`${B}/placement/config`]: () => json(200, { maxRetakes: null }),
    })
    render(
      <QueryClientProvider client={makeQueryClient()}>
        <RouterProvider router={createMemoryRouter(examRoutes, { initialEntries: ['/de-thi/3'] })} />
      </QueryClientProvider>,
    )
  }

  test('đề IELTS có ba kỹ năng và lưu vào đường dẫn đề đầu vào', async () => {
    const puts: unknown[] = []
    open('IELTS', puts)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Thêm mốc Đọc' }))
    expect(screen.queryByRole('button', { name: 'Thêm mốc Viết' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'bảng chung' })).toHaveAttribute('href', '/quan-tri/cms/de-thi/quy-doi')
    await user.type(screen.getByLabelText('Đọc dòng 1 từ %'), '50')
    await user.type(screen.getByLabelText('Đọc dòng 1 band'), '6')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'READING', minPercent: 50, band: 6 }] }])
  })

  test('đề CEFR không có khối bảng band', async () => {
    open('CEFR')
    expect(await screen.findByText('Bảng quy đổi trình độ')).toBeInTheDocument()
    expect(screen.queryByText('Bảng quy đổi band của đề')).not.toBeInTheDocument()
  })
})
