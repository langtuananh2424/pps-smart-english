import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { Answer, Answers, BankGroup, Question } from '../practice/types'
import { QuestionsPane } from './QuestionsPane'
import type { Part } from './types'

const q = (id: number, type: string, payload: unknown): Question => ({ id, type, prompt: 'P' + id, payload })
const group = (layout: BankGroup['layout']): BankGroup => ({ id: 1, title: null, instruction: 'Complete', passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, layout })

function mount(part: Part) {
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
    const part: Part = {
      key: 'g1', first: 4, questions: [q(21, 'IELTS_TABLE', { slot: 'a' }), q(22, 'IELTS_TABLE', { slot: 'b' })],
      group: group({ kind: 'TABLE', header: ['Day', 'Cost'], rows: [['Mon', '{a}'], ['Tue', '{b}']] }),
    }
    const { get, focus } = mount(part)
    expect(screen.getByText('Questions 5–6')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Câu 6'), '12')
    await userEvent.type(screen.getByLabelText('Câu 5'), '7')
    expect(get()).toEqual({ 21: { text: '7' }, 22: { text: '12' } })
    expect(focus).toContain(22)
    expect(document.getElementById('ielts-q-21')).toContainElement(screen.getByLabelText('Câu 5'))
  })

  test('HEADINGS: danh sách hiện một lần, mỗi câu một dropdown', async () => {
    const part: Part = {
      key: 'g1', first: 0, questions: [q(1, 'IELTS_MATCH_HEADINGS', { paragraph: 'A' }), q(2, 'IELTS_MATCH_HEADINGS', { paragraph: 'B' })],
      group: group({ kind: 'OPTIONS', title: 'List of headings', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }], reuse: false }),
    }
    const { get } = mount(part)
    expect(screen.getAllByText('Origins')).toHaveLength(1)
    const [first, second] = screen.getAllByRole('radiogroup', { name: 'Chọn đáp án' })
    await userEvent.click(within(second).getByRole('radio', { name: 'ii. Decline' }))
    await userEvent.click(within(first).getByRole('radio', { name: 'i. Origins' }))
    expect(get()).toEqual({ 1: { option: 'i' }, 2: { option: 'ii' } })
  })

  test('nhóm không bố cục: TFNG vẫn là câu thường', async () => {
    const part: Part = { key: 'g1', first: 0, questions: [q(1, 'IELTS_TFNG', { statement: 's' })], group: group(null) }
    const { get } = mount(part)
    await userEvent.click(screen.getByRole('radio', { name: /True/ }))
    expect(get()[1]).toEqual({ value: 'TRUE' })
  })

  test('FORM nhiều câu trong chế độ retry: gộp thành một nút Kiểm tra chung cho các câu chưa khóa', async () => {
    const part: Part = {
      key: 'g1', first: 3,
      questions: [q(4, 'IELTS_FORM', { slot: 'a' }), q(5, 'IELTS_FORM', { slot: 'b' })],
      group: group({ kind: 'FORM', rows: [{ label: 'Meeting point', slot: 'a' }, { label: 'Day', slot: 'b' }] }),
    }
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
})
