import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import { CheckBar } from './CheckBar'
import type { CheckState, GroupLayout, Question } from './types'

// D-163 (tester): đáp án hiện ở CheckBar khi khóa sai, với các dạng tự chấm khác nhau.
const locked = (correctAnswer: CheckState['correctAnswer'], explanation: string | null = 'Giải thích X'): CheckState =>
  ({ questionId: 1, correct: false, checksLeft: 0, wrongCount: 3, correctAnswer, explanation })
const q = (type: string, extra: Partial<Question> = {}): Question => ({ id: 1, type, prompt: 'Đề', payload: {}, ...extra }) as Question

function show(state: CheckState | undefined, question: Question, layout?: GroupLayout | null) {
  mockApi({ '/api/grammar-elements': () => json(200, [{ code: 'SUBJECT', name: 'Chủ ngữ', colorHex: null }]) })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <CheckBar state={state} question={question} layout={layout} canCheck pending={false} onCheck={() => {}} />
    </QueryClientProvider>,
  )
}
const answerLine = () => screen.getByText('Đáp án đúng:').nextSibling?.textContent

describe('CheckBar hiện đáp án khi khóa sai (D-163)', () => {
  test('CHOICE_MANY: liệt kê mọi lựa chọn đúng', () => {
    show(locked({ choiceIds: [5, 6] }), q('CHOICE_MANY', { choices: [{ id: 5, label: 'A', content: 'So' }, { id: 6, label: 'B', content: 'But' }, { id: 7, label: 'C', content: 'And' }] }))
    expect(answerLine()).toBe('A. So; B. But')
    expect(screen.getByText('Giải thích X')).toBeInTheDocument()
  })

  test('GAP_FILL hộp từ: đáp án đúng hiện chữ, không hiện id', () => {
    const payload = { text: '{b1} {b2}', gaps: [{ id: 'b1', mode: 'BANK' }, { id: 'b2', mode: 'BANK' }], bank: { words: [{ id: 'w1', text: 'went' }, { id: 'w2', text: 'saw' }] } }
    show(locked({ gaps: { b1: { option: 'w1' }, b2: { option: 'w2' } } }), q('GAP_FILL', { payload }))
    expect(answerLine()).toBe('b1: went; b2: saw')
  })

  test('PICK_IN_TEXT: dùng tên yếu tố từ máy chủ', async () => {
    show(locked({ spans: [{ start: 0, end: 1, element: 'SUBJECT' }] }), q('PICK_IN_TEXT', { payload: { tokens: ['The', 'cat', 'sleeps'] } }))
    expect(await screen.findByText('The cat (Chủ ngữ)')).toBeInTheDocument()
  })

  test('ORDER: đáp án là câu đúng', () => {
    show(locked({ accepted: ['Go home'] }), q('ORDER', { payload: { join: 'SPACE', units: [{ id: 'b1', text: 'home' }, { id: 'b2', text: 'Go' }] } }))
    expect(answerLine()).toBe('Go home')
  })

  test('ORDER xếp chữ cái: nhiều đáp án cách nhau dấu gạch', () => {
    show(locked({ accepted: ['apple', 'Apple'] }), q('ORDER', { payload: { join: 'NONE', units: [{ id: 'x1', text: 'p' }] } }))
    expect(answerLine()).toBe('apple / Apple')
  })

  test('MATCH_HEADINGS dùng danh sách lựa chọn của nhóm', () => {
    show(locked({ option: 'ii' }), q('MATCH', { variant: 'MATCH_HEADINGS', payload: { item: 'B' } }), { kind: 'OPTIONS', options: [{ id: 'i', text: 'Một' }, { id: 'ii', text: 'Hai' }] })
    expect(answerLine()).toBe('ii. Hai')
  })

  test('GAP_FILL Cách B (hộp từ) dùng hộp từ của nhóm', () => {
    show(locked({ option: 'w2' }), q('GAP_FILL', { variant: 'SUMMARY', payload: { slot: 's', mode: 'BANK' } }), { kind: 'TEXT', html: '', bank: { words: [{ id: 'w1', text: 'rain' }, { id: 'w2', text: 'sun' }] } })
    expect(answerLine()).toBe('sun')
  })

  test('explanation null: chỉ có dòng đáp án, không có dòng Giải thích', () => {
    show(locked({ choiceId: 5 }, null), q('CHOICE_ONE', { choices: [{ id: 5, label: 'A', content: 'So' }] }))
    expect(answerLine()).toBe('A. So')
    expect(screen.queryByText('Giải thích:')).not.toBeInTheDocument()
  })

  test('không có đáp án lẫn giải thích: chỉ báo Cần sửa', () => {
    show(locked(null, null), q('CHOICE_ONE'))
    expect(screen.getByRole('status')).toHaveTextContent('Cần sửa')
    expect(screen.queryByText('Đáp án đúng:')).not.toBeInTheDocument()
  })

  test('giải thích chứa HTML hiển thị như chữ (không chèn mã)', () => {
    show(locked({ choiceId: 5 }, '<img src=x onerror=alert(1)>'), q('CHOICE_ONE', { choices: [{ id: 5, label: 'A', content: 'So' }] }))
    expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeInTheDocument()
    expect(document.querySelector('img')).toBeNull()
  })

  test('câu còn lượt hoặc đã đúng: không hiện đáp án dù phản hồi có trường này', () => {
    show({ questionId: 1, correct: false, checksLeft: 1, wrongCount: 2, correctAnswer: { choiceId: 5 }, explanation: 'Lộ' }, q('CHOICE_ONE', { choices: [{ id: 5, label: 'A', content: 'So' }] }))
    expect(screen.queryByText('Đáp án đúng:')).not.toBeInTheDocument()
    expect(screen.queryByText('Lộ')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Cần sửa, thử lại nhé')
  })
})
