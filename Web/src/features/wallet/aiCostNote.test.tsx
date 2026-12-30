import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import { AiCostNote } from './AiCostNote'

const est = (over: object) => ({ task: 'WRITING_TASK2', cost: 3, available: 12, free: false, perSet: false, ...over })
const URL = '/api/me/quota/estimate?kind=WRITING&questionId=7&attemptId=5'

function mount() {
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <MemoryRouter>
        <AiCostNote target={{ kind: 'WRITING', questionId: 7, attemptId: 5 }} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('báo số lượt sẽ trừ và còn lại, gửi đúng câu và lượt', async () => {
  const calls = mockApi({ [URL]: () => json(200, est({})) })
  mount()
  expect(await screen.findByText('Chấm bài trừ 3 lượt · còn 12 lượt')).toBeInTheDocument()
  expect(calls).toContain(URL)
})

test('không đủ lượt thì nói rõ và có link mua thêm', async () => {
  mockApi({ [URL]: () => json(200, est({ available: 1 })) })
  mount()
  expect(await screen.findByText(/Cần 3 lượt chấm, bạn còn 1/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
})

test('bài giao không trừ lượt', async () => {
  mockApi({ [URL]: () => json(200, est({ free: true })) })
  mount()
  expect(await screen.findByText('Bài được giao: không trừ lượt chấm.')).toBeInTheDocument()
})

test('lỗi thì không hiện gì', async () => {
  const calls = mockApi({ [URL]: () => json(500, { error: { code: 'X', message: 'x' } }) })
  mount()
  await vi.waitFor(() => expect(calls).toContain(URL))
  expect(screen.queryByText(/lượt/)).not.toBeInTheDocument()
})
