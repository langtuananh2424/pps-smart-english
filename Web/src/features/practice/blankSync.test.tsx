import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { Player } from './Player'
import type { Bank, Question } from './types'

vi.mock('./api', async (orig) => ({ ...(await orig<typeof import('./api')>()), fetchProgress: async () => ({ attemptId: 5, paused: false, answers: [] }) }))

// FR-EX-04: chọn ô điền trong bố cục nhóm thì thanh số câu nhảy tới câu tương ứng, ô vẫn giữ con trỏ để gõ tiếp.
test('bấm hoặc Tab vào ô điền: thanh số câu nhảy theo, không mất con trỏ và chữ đã gõ', async () => {
  const gap = (id: number): Question => ({ id, type: 'GAP_FILL', prompt: `Câu ${id}`, payload: { slot: `s${id}` }, groupId: 9 })
  const bank = {
    id: 1, title: 'Bài', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [gap(11), gap(12), gap(13)],
    groups: [{ id: 9, title: 'Phiếu', instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, layout: { kind: 'FORM', title: 'Booking', rows: [11, 12, 13].map((n) => ({ label: `Dòng ${n}`, slot: `s${n}` })) } }],
  } as Bank
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><Player bank={bank} attemptId={5} onDone={() => {}} /></MemoryRouter>
    </QueryClientProvider>,
  )
  const user = userEvent.setup()
  const number = (n: number) => screen.getByRole('button', { name: new RegExp(`^Câu ${n}(,|$)`) })
  const second = await screen.findByRole('textbox', { name: 'Câu 2' })
  expect(number(1)).toHaveAttribute('aria-current', 'step')

  await user.click(second)
  expect(number(2)).toHaveAttribute('aria-current', 'step')
  await user.keyboard('seat')
  expect(screen.getByRole('textbox', { name: 'Câu 2' })).toHaveValue('seat')

  await user.tab()
  expect(screen.getByRole('textbox', { name: 'Câu 3' })).toHaveFocus()
  expect(number(3)).toHaveAttribute('aria-current', 'step')
  expect(number(2)).not.toHaveAttribute('aria-current')
})
