import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { Player } from './Player'
import type { Bank, BankGroup, Question } from './types'

vi.mock('./api', async (orig) => ({ ...(await orig<typeof import('./api')>()), fetchProgress: async () => ({ attemptId: 5, paused: false, answers: [] }) }))

// D-212 / FR-EX-04: hướng dẫn chung của nhóm hiện ở mọi câu của nhóm, dạng văn bản thuần.
const grp = (extra: Partial<BankGroup> = {}): BankGroup => ({ id: 9, title: 'Nhóm', instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, ...extra })
const choice = (id: number, groupId?: number): Question => ({ id, type: 'CHOICE_ONE', prompt: `Câu hỏi ${id}`, payload: {}, groupId, choices: [{ id: id * 10, label: 'A', content: 'x' }, { id: id * 10 + 1, label: 'B', content: 'y' }] })
const bank = (groups: BankGroup[], questions: Question[]): Bank => ({ id: 1, title: 'Bài', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions, groups })

function mount(b: Bank) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={qc}>
      <MemoryRouter><Player bank={b} attemptId={5} onDone={() => {}} /></MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Player hiện hướng dẫn chung của nhóm', () => {
  test('nhóm có instruction: hiện ở cả hai câu của nhóm, văn bản thuần không dựng HTML', async () => {
    mount(bank([grp({ instruction: 'Đọc kỹ rồi chọn <b>một</b> đáp án' })], [choice(1, 9), choice(2, 9)]))
    const first = await screen.findByText('Đọc kỹ rồi chọn <b>một</b> đáp án')
    expect(first.querySelector('b')).toBeNull()
    expect(first.compareDocumentPosition(screen.getByText(/Câu 1\/2/)) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy() // nằm trên dòng "Câu n/N"
    await userEvent.click(screen.getByRole('radio', { name: /x/ }))
    await userEvent.click(screen.getByRole('button', { name: /Câu tiếp|Tiếp/ }))
    expect(await screen.findByText(/Câu 2\/2/)).toBeInTheDocument()
    expect(screen.getByText('Đọc kỹ rồi chọn <b>một</b> đáp án')).toBeInTheDocument()
  })

  test('hai cột (có bài đọc) vẫn hiện hướng dẫn trên dòng câu', async () => {
    mount(bank([grp({ instruction: 'Trả lời theo bài đọc', passageHtml: '<p>Bài đọc</p>' })], [choice(1, 9)]))
    expect(await screen.findByText('Trả lời theo bài đọc')).toBeInTheDocument()
  })

  test('nhóm không có instruction, hoặc câu không thuộc nhóm: không hiện dòng hướng dẫn', async () => {
    mount(bank([grp()], [choice(1, 9)]))
    await screen.findByText(/Câu 1\/1/)
    expect(screen.queryByText(/Đọc kỹ|Trả lời theo/)).toBeNull()
    expect(document.querySelectorAll('article p').length).toBeGreaterThan(0)
    expect(document.querySelector('article p.whitespace-pre-line')).toBeNull()
  })
})

describe('Số câu theo sách (D-215)', () => {
  test('nhóm "Ex. 2": ghi tên Ex., số câu của Ex. và vị trí trong cả bộ', async () => {
    mount(bank([grp({ id: 8, title: 'Ex. 1' }), grp({ id: 9, title: 'Ex. 2: Grammar', sortOrder: 1 })], [choice(1, 8), choice(2, 8), choice(3, 9)]))
    expect(await screen.findByText(/^Ex\. 1 · Câu 1 \(1\/3\)/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Câu 3' }))
    expect(await screen.findByText(/^Ex\. 2 · Câu 1 \(3\/3\)/)).toBeInTheDocument()
  })
})

// D-220: phần A, B nằm trong bài (Ex.) dùng bài đọc, hướng dẫn, audio của bài.
describe('Phần A, B trong bài', () => {
  const ex = (extra: Partial<BankGroup> = {}) => grp({ id: 6, title: 'Ex. 6', instruction: 'Đọc đoạn văn', passageHtml: '<p>Đoạn văn chung</p>', ...extra })
  const parts = [grp({ id: 7, title: 'Ex. 6A', instruction: 'Đúng hay sai', partId: 6, sortOrder: 1 }), grp({ id: 8, title: 'Ex. 6B', instruction: 'Trả lời câu hỏi', partId: 6, sortOrder: 2 })]

  test('làm câu ở A rồi sang B đều thấy đoạn văn và hướng dẫn của bài, kèm hướng dẫn riêng', async () => {
    mount(bank([ex(), ...parts], [choice(1, 7), choice(2, 8)]))
    expect(await screen.findByText('Đoạn văn chung')).toBeInTheDocument()
    expect(screen.getByText('Đọc đoạn văn')).toBeInTheDocument()
    expect(screen.getByText('Đúng hay sai')).toBeInTheDocument()
    expect(screen.getByText(/^Ex\. 6A · Câu 1 \(1\/2\)/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Câu 2' }))
    expect(await screen.findByText('Trả lời câu hỏi')).toBeInTheDocument()
    expect(screen.getByText('Đoạn văn chung')).toBeInTheDocument()
    expect(screen.queryByText('Đúng hay sai')).toBeNull()
  })

  test('audio đặt ở bài thì phần A có thanh nghe', async () => {
    mount(bank([ex({ passageHtml: null, hasAudio: true, audioDurationMs: 1000 }), ...parts], [choice(1, 7)]))
    await screen.findByText('Đúng hay sai')
    expect(screen.getByLabelText('Audio')).toBeInTheDocument()
  })

  test('bài không có phần chung: chỉ hiện tên và hướng dẫn của phần', async () => {
    mount(bank([ex({ passageHtml: null, instruction: null }), ...parts], [choice(1, 7)]))
    expect(await screen.findByText('Ex. 6A')).toBeInTheDocument()
    expect(screen.getByText('Đúng hay sai')).toBeInTheDocument()
  })
})
