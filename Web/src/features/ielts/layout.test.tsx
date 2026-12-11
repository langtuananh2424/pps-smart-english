import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { Answer, Answers, BankGroup, Question } from '../practice/types'
import { QuestionsPane } from './QuestionsPane'
import type { Part } from './types'

const q = (id: number, type: string, payload: unknown, variant?: string): Question => ({ id, type, variant, prompt: 'P' + id, payload })
const group = (layout: BankGroup['layout']): BankGroup => ({ id: 1, title: null, instruction: 'Complete', passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, layout })

type Flat = Omit<Part, 'sections'>
function mount(flat: Flat | Part) {
  const part: Part = 'sections' in flat ? flat : { ...flat, sections: [{ group: flat.group, questions: flat.questions, first: flat.first }] }
  let answers: Answers = {}
  const focus: number[] = []
  const ui = () => (
    <QuestionsPane part={part} answers={answers} flagged={new Set()} currentId={0} disabled={false} onFocus={(id) => focus.push(id)} onChange={(id, v: Answer | undefined) => { answers = { ...answers, [id]: v }; view.rerender(ui()) }} />
  )
  const view = render(ui())
  return { get: () => answers, focus }
}

describe('khung IELTS với bố cục nhóm (D-154)', () => {
  test('TABLE: số câu tiếp nối từ phần trước, ô gắn đúng câu, bấm vào ô báo câu đang chọn', async () => {
    const part: Flat = {
      key: 'g1', first: 4, questions: [q(21, 'GAP_FILL', { slot: 'a', mode: 'TYPE' }, 'TABLE'), q(22, 'GAP_FILL', { slot: 'b', mode: 'TYPE' }, 'TABLE')],
      group: group({ kind: 'TABLE', header: ['Day', 'Cost'], rows: [['Mon', '{a}'], ['Tue', '{b}']] }),
    }
    const { get, focus } = mount(part)
    expect(screen.getByText('Questions 5–6')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Câu 6'), '12')
    await userEvent.type(screen.getByLabelText('Câu 5'), '7')
    expect(get()).toEqual({ 21: { value: '7' }, 22: { value: '12' } })
    expect(focus).toContain(22)
    expect(document.getElementById('ielts-q-21')).toContainElement(screen.getByLabelText('Câu 5'))
  })

  test('HEADINGS: danh sách hiện một lần, mỗi câu một dropdown', async () => {
    const part: Flat = {
      key: 'g1', first: 0, questions: [q(1, 'MATCH', { item: 'A' }, 'MATCH_HEADINGS'), q(2, 'MATCH', { item: 'B' }, 'MATCH_HEADINGS')],
      group: group({ kind: 'OPTIONS', title: 'List of headings', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }], reuse: false }),
    }
    const { get } = mount(part)
    expect(screen.getAllByText('Origins')).toHaveLength(1)
    const [first, second] = screen.getAllByRole('radiogroup', { name: 'Chọn đáp án' })
    await userEvent.click(within(second).getByRole('radio', { name: 'ii. Decline' }))
    await userEvent.click(within(first).getByRole('radio', { name: 'i. Origins' }))
    expect(get()).toEqual({ 1: { value: 'i' }, 2: { value: 'ii' } })
  })

  test('GRID: cả nhóm là một bảng, bấm ô ghi đáp án {value} vào đúng câu', async () => {
    const part: Flat = {
      key: 'g1', first: 0, questions: [q(1, 'MATCH', { item: 'Para A' }, 'MATCH_HEADINGS'), q(2, 'MATCH', { item: 'Para B' }, 'MATCH_HEADINGS')],
      group: group({ kind: 'OPTIONS', display: 'GRID', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }] }),
    }
    const { get } = mount(part)
    expect(screen.getAllByRole('table')).toHaveLength(1)
    expect(screen.getByRole('rowheader', { name: /Para B/ })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: 'Câu 2: ii. Decline' }))
    await userEvent.click(screen.getByRole('radio', { name: 'Câu 1: i. Origins' }))
    expect(get()).toEqual({ 1: { value: 'i' }, 2: { value: 'ii' } })
    expect(screen.getByRole('radio', { name: 'Câu 2: ii. Decline' })).toHaveAttribute('aria-checked', 'true')
    await userEvent.click(screen.getByRole('radio', { name: 'Câu 2: ii. Decline' }))
    expect(get()[2]).toBeUndefined()
  })

  test('nhóm không bố cục: TFNG vẫn là câu thường', async () => {
    const part: Flat = { key: 'g1', first: 0, questions: [q(1, 'TRUE_FALSE', { statement: 's' }, 'TFNG')], group: group(null) }
    const { get } = mount(part)
    await userEvent.click(screen.getByRole('radio', { name: /True/ }))
    expect(get()[1]).toEqual({ value: 'TRUE' })
  })

  test('FORM nhiều câu trong chế độ retry: gộp thành một nút Kiểm tra chung cho các câu chưa khóa', async () => {
    const part: Part = {
      key: 'g1', first: 3,
      questions: [q(4, 'GAP_FILL', { slot: 'a', mode: 'TYPE' }, 'FORM'), q(5, 'GAP_FILL', { slot: 'b', mode: 'TYPE' }, 'FORM')],
      group: group({ kind: 'FORM', rows: [{ label: 'Meeting point', slot: 'a' }, { label: 'Day', slot: 'b' }] }),
      sections: [],
    }
    part.sections = [{ group: part.group, questions: part.questions, first: part.first }]
    let answers: Answers = {}
    const checked: number[][] = []
    const ui = (checks: Record<number, { questionId: number; correct: boolean; checksLeft: number; wrongCount: number }> = {}) => (
      <QuestionsPane
        part={part}
        answers={answers}
        flagged={new Set()}
        currentId={4}
        disabled={false}
        onFocus={() => {}}
        onChange={(id, v) => { answers = { ...answers, [id]: v }; view.rerender(ui(checks)) }}
        retry={{ checks, pending: false, onCheck: () => {}, onCheckMany: (ids) => checked.push(ids), totalQuestions: 2 }}
      />
    )
    const view = render(ui())
    const btn = () => screen.getByRole('button', { name: 'Kiểm tra' })
    expect(screen.getAllByRole('button', { name: 'Kiểm tra' })).toHaveLength(1)
    expect(btn()).toBeDisabled()

    await userEvent.type(screen.getByLabelText('Câu 4'), 'main gate')
    expect(btn()).toBeDisabled()

    await userEvent.type(screen.getByLabelText('Câu 5'), 'Saturday')
    expect(btn()).toBeEnabled()
    await userEvent.click(btn())
    expect(checked).toEqual([[4, 5]])

    view.rerender(ui({
      4: { questionId: 4, correct: true, checksLeft: 2, wrongCount: 0 },
      5: { questionId: 5, correct: false, checksLeft: 1, wrongCount: 1 },
    }))
    await userEvent.click(btn())
    expect(checked).toEqual([[4, 5], [5]])
  })

  test('Phần có câu trực tiếp rồi nhóm con: mỗi section một chỉ dẫn, số câu liên tục (D-182)', () => {
    const top = { ...group(null), id: 1, instruction: 'Part intro' }
    const sub = { ...group(null), id: 2, instruction: 'Sub group', partId: 1 }
    const qs = [q(1, 'TRUE_FALSE', { statement: 'a' }, 'TFNG'), q(2, 'TRUE_FALSE', { statement: 'b' }, 'TFNG')]
    mount({ key: 'g1', first: 0, group: top, questions: qs, sections: [{ group: top, questions: [qs[0]], first: 0 }, { group: sub, questions: [qs[1]], first: 1 }] })
    expect(screen.getAllByLabelText('Câu hỏi')).toHaveLength(2)
    expect(screen.getByText('Question 1')).toBeInTheDocument()
    expect(screen.getByText('Question 2')).toBeInTheDocument()
    expect(screen.getByText('Sub group')).toBeInTheDocument()
  })
})
