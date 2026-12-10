import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describeAnswer } from '../describe'
import type { Answer, Question } from '../types'
import { rendererOf, isAnswered, isAnswerable } from './registry'

const q = (type: string, payload: unknown, extra: Partial<Question> = {}): Question => ({ id: 1, type, prompt: 'P', payload, ...extra })

// Dựng renderer có state, trả mảng các giá trị onChange đã phát ra.
function mount(question: Question, initial?: Answer) {
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value = initial
  const ui = () => <Component question={question} value={value} onChange={(v) => { value = v; out.push(v); view.rerender(ui()) }} />
  const view = render(ui())
  return out
}

const choices = [{ id: 5, label: 'A', content: 'One' }, { id: 6, label: 'B', content: 'Two' }, { id: 7, label: 'C', content: 'Three' }]

describe('5 kiểu chấm mới', () => {
  test('đều đăng ký', () => {
    for (const t of ['CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH_OPTIONS']) expect(isAnswerable(t)).toBe(true)
  })

  test('CHOICE_MANY bật/tắt, tắt hết thì undefined', async () => {
    const out = mount(q('CHOICE_MANY', null, { choices }))
    await userEvent.click(screen.getByRole('checkbox', { name: /One/ }))
    await userEvent.click(screen.getByRole('checkbox', { name: /Three/ }))
    expect(out.at(-1)).toEqual({ choiceIds: [5, 7] })
    await userEvent.click(screen.getByRole('checkbox', { name: /One/ }))
    await userEvent.click(screen.getByRole('checkbox', { name: /Three/ }))
    expect(out.at(-1)).toBeUndefined()
    expect(isAnswered('CHOICE_MANY', { choiceIds: [] })).toBe(false)
    expect(isAnswered('CHOICE_MANY', { choiceIds: [5] })).toBe(true)
  })

  test('TRUE_FALSE giữ nguyên mã option', async () => {
    const out = mount(q('TRUE_FALSE', null, { variant: 'TFNG' }))
    await userEvent.click(screen.getByRole('radio', { name: /Not given/ }))
    expect(out.at(-1)).toEqual({ value: 'NOT_GIVEN' })
    expect(isAnswered('TRUE_FALSE', undefined)).toBe(false)
    expect(isAnswered('TRUE_FALSE', { value: 'YES' })).toBe(true)
  })

  test('GAP_FILL gõ chữ: nhập, rỗng thì undefined, cảnh báo vượt maxWords', async () => {
    const out = mount(q('GAP_FILL', { gaps: [{ id: '1', mode: 'TYPE', maxWords: 2 }] }))
    const input = screen.getByLabelText(/Câu trả lời của bạn/)
    expect(screen.getByText(/Tối đa 2 từ/)).toBeInTheDocument()
    await userEvent.type(input, 'a b c')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'a b c' } })
    expect(screen.getByRole('alert')).toBeInTheDocument()
    await userEvent.clear(input)
    expect(out.at(-1)).toBeUndefined()
    expect(isAnswered('GAP_FILL', { gaps: { 1: '  ' } })).toBe(false)
  })

  test('GAP_FILL: maxWords chỉ đếm nội dung sau khi bỏ dấu câu ở cuối', () => {
    mount(q('GAP_FILL', { gaps: [{ id: '1', mode: 'TYPE', maxWords: 2 }] }), { gaps: { 1: 'Ice\u00a0  cream . ?' } })
    expect(screen.getByText(/Tối đa 2 từ/)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('GAP_FILL hộp từ: khóa từ đã dùng khi không cho trùng, lưu id từ', async () => {
    const out = mount(q('GAP_FILL', { text: 'A {1}. B {2}.', gaps: [{ id: '1', mode: 'BANK' }, { id: '2', mode: 'BANK' }], bank: { words: [{ id: 'w1', text: 'because' }, { id: 'w2', text: 'however' }], reuse: false } }))
    await userEvent.click(screen.getByRole('button', { name: 'because' }))
    expect(out.at(-1)).toEqual({ gaps: { 1: 'w1' } })
    expect(screen.getByRole('button', { name: 'because' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'however' })).toBeEnabled()
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ từ because ở chỗ trống 1' }))
    expect(out.at(-1)).toBeUndefined()
    expect(screen.getByRole('button', { name: 'because' })).toBeEnabled()
  })

  test('GAP_FILL hộp từ: reuse cho trùng từ', async () => {
    const out = mount(q('GAP_FILL', { text: 'A {1}. B {2}.', gaps: [{ id: '1', mode: 'BANK' }, { id: '2', mode: 'BANK' }], bank: { words: [{ id: 'w1', text: 'so' }], reuse: true } }))
    await userEvent.click(screen.getByRole('button', { name: 'so' }))
    expect(screen.getByRole('button', { name: 'so' })).toBeEnabled()
    await userEvent.click(screen.getByRole('button', { name: 'so' }))
    expect(out.at(-1)).toEqual({ gaps: { 1: 'w1', 2: 'w1' } })
    expect(isAnswered('GAP_FILL', { gaps: { 1: '' } })).toBe(false)
  })

  test('GAP_FILL chọn trong danh sách và nhiều chỗ gõ chữ trong đoạn văn', async () => {
    const payload = { text: 'I {1} home and {2} tea.', gaps: [
      { id: '1', mode: 'SELECT', options: [{ id: 'o1', text: 'went' }, { id: 'o2', text: 'go' }] },
      { id: '2', mode: 'TYPE', label: 'Động từ' },
    ] }
    const out = mount(q('GAP_FILL', payload))
    await userEvent.selectOptions(screen.getByLabelText('Chỗ trống 1'), 'o1')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'o1' } })
    await userEvent.type(screen.getByLabelText('Động từ'), 'd')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'o1', 2: 'd' } })
  })

  test('GAP_FILL Cách B (slot): gõ chữ lưu {value}, chọn từ danh sách lưu id', async () => {
    const typed = mount(q('GAP_FILL', { slot: 's1', mode: 'TYPE' }))
    await userEvent.type(screen.getByLabelText(/Câu trả lời của bạn/), 'x')
    expect(typed.at(-1)).toEqual({ value: 'x' })
    expect(isAnswered('GAP_FILL', { value: ' ' })).toBe(false)
    expect(isAnswered('GAP_FILL', { value: 'o1' })).toBe(true)
  })

  test('MATCH_OPTIONS chọn và bỏ chọn', async () => {
    const payload = { items: [{ id: 'i1', text: 'Para 1' }], options: [{ id: 'o1', text: 'More jobs' }, { id: 'o2', text: 'Less rain' }] }
    const out = mount(q('MATCH_OPTIONS', payload))
    await userEvent.click(screen.getByRole('radio', { name: 'B. Less rain' }))
    expect(out.at(-1)).toEqual({ matches: { i1: 'o2' } })
    expect(screen.getByRole('list', { name: 'Ngân hàng đáp án' })).toHaveTextContent('More jobs')
    await userEvent.click(screen.getByRole('radio', { name: 'B. Less rain' }))
    expect(out.at(-1)).toBeUndefined()
    expect(isAnswered('MATCH_OPTIONS', { matches: { i1: 'o1' } })).toBe(true)
  })

  test('MATCH_OPTIONS làm xám đáp án đã chọn ở câu khác và chuyển như công tắc', async () => {
    const payload = {
      items: [
        { id: 'i1', text: 'Desc 1' },
        { id: 'i2', text: 'Desc 2' },
        { id: 'i3', text: 'Desc 3' },
      ],
      options: [
        { id: 'o1', text: 'station' },
        { id: 'o2', text: 'fare' },
      ],
    }
    const out = mount(q('MATCH_OPTIONS', payload))
    const radiosB = screen.getAllByRole('radio', { name: 'B. fare' })
    await userEvent.click(radiosB[0])
    expect(out.at(-1)).toEqual({ matches: { i1: 'o2' } })
    expect(radiosB[0]).toHaveAttribute('aria-checked', 'true')
    expect(radiosB[1]).toHaveClass('bg-muted', 'text-ink-muted')
    expect(radiosB[2]).toHaveClass('bg-muted', 'text-ink-muted')
    expect(radiosB[2]).toBeEnabled()

    await userEvent.click(radiosB[2])
    expect(out.at(-1)).toEqual({ matches: { i3: 'o2' } })
    expect(radiosB[0]).toHaveAttribute('aria-checked', 'false')
    expect(radiosB[0]).toHaveClass('bg-muted', 'text-ink-muted')
    expect(radiosB[2]).toHaveAttribute('aria-checked', 'true')
    expect(radiosB[2]).toHaveClass('border-brand', 'bg-subtle')
  })

  test('disabled khóa tương tác', () => {
    const { Component } = rendererOf('TRUE_FALSE')
    render(<Component question={q('TRUE_FALSE', null, { variant: 'TF' })} value={undefined} onChange={() => {}} disabled />)
    expect(screen.getByRole('radio', { name: /True/ })).toBeDisabled()
  })
})

describe('describeAnswer cho 5 kiểu mới', () => {
  test('CHOICE_MANY', () => {
    const question = q('CHOICE_MANY', null, { choices })
    expect(describeAnswer(question, { choiceIds: [5, 7] })).toBe('A. One; C. Three')
    expect(describeAnswer(question, { choiceIds: [] })).toBeNull()
  })
  test('TRUE_FALSE: bài làm và đáp án đều dùng {value}', () => {
    const question = q('TRUE_FALSE', null, { variant: 'YNNG' })
    expect(describeAnswer(question, { value: 'NOT_GIVEN' })).toBe('Not given')
    expect(describeAnswer(question, { value: 'YES' })).toBe('Yes')
  })
  test('GAP_FILL một chỗ: bài làm là chữ, đáp án là {accepted}', () => {
    const question = q('GAP_FILL', { gaps: [{ id: '1', mode: 'TYPE' }] })
    expect(describeAnswer(question, { gaps: { 1: 'cat' } })).toBe('cat')
    expect(describeAnswer(question, { gaps: { 1: { accepted: ['cat', 'cats'] } } })).toBe('cat / cats')
  })
  test('GAP_FILL hộp từ và danh sách: id luôn đổi thành chữ, cả bài làm lẫn đáp án', () => {
    const question = q('GAP_FILL', {
      text: '{1} {2}', gaps: [{ id: '1', mode: 'BANK' }, { id: '2', mode: 'SELECT', options: [{ id: 'o1', text: 'went' }] }],
      bank: { words: [{ id: 'w1', text: 'because' }] },
    })
    expect(describeAnswer(question, { gaps: { 1: 'w1', 2: 'o1' } })).toBe('1: because; 2: went')
    expect(describeAnswer(question, { gaps: { 1: { option: 'w1' }, 2: { option: 'o1' } } })).toBe('1: because; 2: went')
  })
  test('GAP_FILL Cách B: {value} và đáp án {accepted}/{option}', () => {
    const question = q('GAP_FILL', { slot: 's', mode: 'BANK' })
    const layout = { kind: 'TEXT' as const, html: '', bank: { words: [{ id: 'w1', text: 'sunny' }] } }
    expect(describeAnswer(question, { value: 'w1' }, undefined, layout)).toBe('sunny')
    expect(describeAnswer(question, { option: 'w1' }, undefined, layout)).toBe('sunny')
    expect(describeAnswer(q('GAP_FILL', { slot: 's', mode: 'TYPE' }), { accepted: ['30', 'thirty'] })).toBe('30 / thirty')
  })
  test('MATCH_OPTIONS', () => {
    const question = q('MATCH_OPTIONS', { items: [{ id: 'i1', text: 'Para 1' }], options: [{ id: 'o1', text: 'More jobs' }, { id: 'o2', text: 'Less rain' }] })
    expect(describeAnswer(question, { matches: { i1: 'o2' } })).toBe('Para 1 → B. Less rain')
    expect(describeAnswer(question, null)).toBeNull()
  })
})
