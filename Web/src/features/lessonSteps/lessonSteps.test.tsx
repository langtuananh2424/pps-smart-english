import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { previewData, previewGateway, type DraftStep } from '../admin/cms/steps/draft'
import { LessonSteps } from './LessonSteps'
import { STEP_TYPES, type Content, type StepType, type StepsGateway } from './types'

const q = (id: string, extra: object) => ({ id, kind: 'CHOICE_ONE' as const, prompt: `Câu ${id}`, ...extra })
const choice = q('c', { options: [{ id: 'a', text: 'sai' }, { id: 'b', text: 'đúng' }], answer: 'b', hint: 'Nghĩ lại', explanation: 'Vì thế' })

const samples: Record<StepType, Content> = {
  SCENARIO: { lines: [{ text: 'Hello there', vocabulary: [{ id: 'hello', text: 'xin chào' }] }], questions: [choice] },
  PATTERN_HUNT: { tokens: [{ id: 't1', text: 'goes' }], questions: [q('s', { kind: 'SELECT_TOKENS', answer: ['t1'] })] },
  GROUP_SORT: { groups: [{ id: 'g1', text: 'Đếm được' }, { id: 'g2', text: 'Không đếm được' }], questions: [q('g', { kind: 'GROUP_SORT', answer: 'g1' })] },
  RULE: { examples: [{ subject: 'He', sentence: 'He goes' }], table: [[{ text: 'He' }, { questionId: 'r' }]], questions: [q('r', { kind: 'FILL_BLANK', answer: ['goes'] })] },
  ERROR_CORRECTION: { questions: [q('e', { kind: 'ERROR_CORRECTION', options: [{ id: 'x', text: 'go' }], answer: { token: 'x', replacements: ['goes'] } })] },
  QUICK_PRACTICE: { questions: [q('o', { kind: 'ORDERING', options: [{ id: '1', text: 'I' }, { id: '2', text: 'am' }], answer: ['1', '2'] })] },
  REAL_USE: { questions: [q('p', { kind: 'PERSONAL' })] },
  RECAP: { cards: ['Ghi nhớ điều này'] },
  BILINGUAL_READING: { lines: [{ text: 'A cat', translation: 'Con mèo' }] },
}
const draft = (type: StepType, i = 0): DraftStep => ({ key: `${type}${i}`, type, content: samples[type] })

function show(steps: DraftStep[], owner?: string, gateway: StepsGateway = previewGateway(steps)) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <LessonSteps data={previewData(steps, {}, 'Hiểu thì', 10)} gateway={gateway} owner={owner} />
    </QueryClientProvider>,
  )
}
const start = () => userEvent.click(screen.getByRole('button', { name: /Bắt đầu|Học tiếp/ }))
const cam = () => screen.getByRole('region', { name: 'Gợi ý của Cam' })

beforeEach(() => localStorage.clear())

test.each(STEP_TYPES)('dựng được bước %s và đi qua tới kết quả', async (type) => {
  show([draft(type)])
  expect(screen.getByText('1 bước · 10 phút')).toBeInTheDocument()
  await start()
  await userEvent.click(screen.getByRole('button', { name: /Bỏ qua bước|Tiếp tục/ }))
  expect(screen.getByRole('heading', { name: 'Kết quả' })).toBeInTheDocument()
})

test('sai lần 1 gợi ý trong bong bóng Cam, sai lần 2 hiện đáp án và câu quay lại cuối bước', async () => {
  show([draft('QUICK_PRACTICE')].map((s) => ({ ...s, content: { questions: [choice] } })))
  await start()
  await userEvent.click(screen.getByRole('button', { name: 'sai' }))
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  expect(await screen.findByText('Nghĩ lại')).toBeInTheDocument()
  expect(within(cam()).queryByText(/Đáp án/)).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  await waitFor(() => expect(cam()).toHaveTextContent('Đáp án: đúng'))
  expect(cam()).toHaveTextContent('Vì thế')
  expect(screen.getByText('Làm lại: Câu c')).toBeInTheDocument()
})

test('tải lại vẫn còn phần đã làm', async () => {
  const steps = [draft('QUICK_PRACTICE'), draft('REAL_USE', 1)]
  const first = show(steps, '5')
  await start()
  await userEvent.click(screen.getByRole('button', { name: 'I' }))
  await userEvent.click(screen.getByRole('button', { name: 'am' }))
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  await userEvent.click(screen.getByRole('button', { name: 'Tiếp tục' }))
  first.unmount()
  show(steps, '5')
  await start()
  expect(screen.getByText('2/2')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: '← Trước' }))
  expect(screen.getByText('Đúng')).toBeInTheDocument()
})

test('mất mạng khi kiểm và khi hoàn thành: giữ câu trả lời, báo và cho thử lại', async () => {
  const steps = [draft('QUICK_PRACTICE')].map((s) => ({ ...s, content: { questions: [choice] } }))
  let online = false
  const base = previewGateway(steps)
  const need = () => (online ? Promise.resolve() : Promise.reject(new Error('offline')))
  show(steps, '5', { check: async (...a) => { await need(); return base.check(...a) }, pass: need, complete: need })
  await start()
  await userEvent.click(screen.getByRole('button', { name: 'đúng' }))
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  await waitFor(() => expect(cam()).toHaveTextContent('Mất mạng'))
  expect(screen.getByRole('button', { name: 'đúng' })).toHaveAttribute('aria-pressed', 'true')
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua bước' }))
  expect(await screen.findByText('Chưa lưu được hoàn thành.')).toBeInTheDocument()
  online = true
  await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
  await waitFor(() => expect(screen.queryByText('Chưa lưu được hoàn thành.')).not.toBeInTheDocument())
})
