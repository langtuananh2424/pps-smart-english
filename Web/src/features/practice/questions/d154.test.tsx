import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describeAnswer } from '../describe'
import { GroupLayoutView, LayoutHead } from '../layout'
import type { Answer, Answers, GroupLayout, Question } from '../types'
import { isAnswered, rendererOf } from './registry'

const q = (id: number, type: string, payload: unknown, variant?: string): Question => ({ id, type, variant, prompt: 'P', payload })
// GAP_FILL Cách B (một chỗ trống của bố cục nhóm) và chép chính tả (Cách A, một chỗ trống không có text).
const slot = (id: number, variant: string, s: string, extra: object = {}) => q(id, 'GAP_FILL', { slot: s, mode: 'TYPE', ...extra }, variant)
const dict = (maxWords: number) => q(1, 'GAP_FILL', { gaps: [{ id: '1', mode: 'TYPE', maxWords }] }, 'DICTATION')

function mount(question: Question, layout?: GroupLayout, initial?: Answer) {
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value = initial
  const ui = () => <Component question={question} layout={layout} value={value} onChange={(v) => { value = v; out.push(v); view.rerender(ui()) }} />
  const view = render(ui())
  return out
}

// Dựng bố cục có state cho nhiều câu.
function mountLayout(layout: GroupLayout, items: Question[]) {
  let answers: Answers = {}
  const ui = () => (
    <GroupLayoutView layout={layout as never} items={items.map((question, i) => ({ question, n: i + 1 }))} answers={answers} onChange={(id, v) => { answers = { ...answers, [id]: v }; view.rerender(ui()) }} />
  )
  const view = render(ui())
  return () => answers
}

describe('D-154 kiểu luyện tập', () => {
  test('ORDER xếp chữ cái: chạm chữ để xếp, chạm lại để gỡ', async () => {
    const out = mount(q(1, 'ORDER', { join: 'NONE', units: [{ id: 'a', text: 'c' }, { id: 'b', text: 'a' }, { id: 'c', text: 't' }] }))
    await userEvent.click(screen.getByRole('button', { name: 'Chữ c' }))
    await userEvent.click(screen.getByRole('button', { name: 'Chữ a' }))
    expect(out.at(-1)).toEqual({ order: ['a', 'b'] })
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ chữ c ở vị trí 1' }))
    expect(out.at(-1)).toEqual({ order: ['b'] })
    await userEvent.click(screen.getByRole('button', { name: 'Chữ a' }))
    expect(out.at(-1)).toBeUndefined()
    expect(isAnswered('ORDER', { order: ['a'] })).toBe(true)
    expect(isAnswered('ORDER', undefined)).toBe(false)
  })

  test('DICTATION: ô nhiều dòng trả {gaps}', async () => {
    const out = mount(dict(3))
    await userEvent.type(screen.getByRole('textbox'), 'a b c d')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'a b c d' } })
    expect(screen.getByRole('alert')).toHaveTextContent('Tối đa 3 từ')
  })

  test('DICTATION: maxWords bỏ dấu câu ở giữa và giữ nguyên chữ gửi lên', async () => {
    const out = mount(dict(2))
    await userEvent.type(screen.getByRole('textbox'), 'Do ; not .')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'Do ; not .' } })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('FORM đứng riêng và trong phiếu', async () => {
    const form: GroupLayout = { kind: 'FORM', title: 'Booking', rows: [{ label: 'Name', slot: 's1' }, { label: 'City', value: 'Hanoi' }, { label: 'Phone', slot: 's2' }] }
    const get = mountLayout(form, [slot(1, 'FORM', 's1'), slot(2, 'FORM', 's2')])
    expect(screen.getByText('Hanoi')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Câu 2'), '0123')
    await userEvent.type(screen.getByLabelText('Câu 1'), 'An')
    expect(get()).toEqual({ 1: { value: 'An' }, 2: { value: '0123' } })
    expect(isAnswered('GAP_FILL', { value: ' ' })).toBe(false)
  })
})

describe('D-154 kiểu IELTS', () => {
  test('TFNG và YNNG giữ mã giá trị', async () => {
    const a = mount(q(1, 'TRUE_FALSE', { statement: 's' }, 'TFNG'))
    await userEvent.click(screen.getByRole('radio', { name: /Not given/ }))
    expect(a.at(-1)).toEqual({ value: 'NOT_GIVEN' })
  })
  test('YNNG', async () => {
    const a = mount(q(1, 'TRUE_FALSE', { statement: 's' }, 'YNNG'))
    await userEvent.click(screen.getByRole('radio', { name: /Yes/ }))
    expect(a.at(-1)).toEqual({ value: 'YES' })
  })

  test('MATCH_HEADINGS: danh sách ở đầu nhóm, mỗi câu chọn nút trả {value}', async () => {
    const layout: GroupLayout = { kind: 'OPTIONS', title: 'List of headings', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }] }
    render(<LayoutHead layout={layout} />)
    expect(screen.getByRole('heading', { name: 'List of headings' })).toBeInTheDocument()
    const out = mount(q(1, 'MATCH', { item: 'B' }, 'MATCH_HEADINGS'), layout)
    await userEvent.click(screen.getByRole('radio', { name: 'ii. Decline' }))
    expect(out.at(-1)).toEqual({ value: 'ii' })
    await userEvent.click(screen.getByRole('radio', { name: 'ii. Decline' }))
    expect(out.at(-1)).toBeUndefined()
  })

  test('MATCH_INFO/FEATURES/ENDINGS/MATCHING/MAP dùng nút chọn {value}', async () => {
    for (const [type, layout] of [
      ['MATCH_INFO', { kind: 'OPTIONS', options: [{ id: 'A', text: 'x' }] }],
      ['MATCH_FEATURES', { kind: 'OPTIONS', options: [{ id: 'A', text: 'x' }] }],
      ['MATCH_ENDINGS', { kind: 'OPTIONS', options: [{ id: 'A', text: 'x' }] }],
      ['MATCHING', { kind: 'OPTIONS', options: [{ id: 'A', text: 'x' }] }],
      ['MAP', { kind: 'MAP', points: [{ id: 'A', x: 1, y: 2 }] }],
    ] as [string, GroupLayout][]) {
      const out = mount(q(1, 'MATCH', { item: 't' }, type), layout)
      await userEvent.click(screen.getByRole('radio', { name: /^A/ }))
      expect(out.at(-1)).toEqual({ value: 'A' })
      expect(isAnswered('MATCH', { value: 'A' })).toBe(true)
      document.body.innerHTML = ''
    }
  })

  test('SENTENCE: câu có chỗ trống trong đoạn, trả {gaps}', async () => {
    const s = mount(q(1, 'GAP_FILL', { text: 'The rain {1} in spring.', gaps: [{ id: '1', mode: 'TYPE' }] }, 'SENTENCE'))
    await userEvent.type(screen.getByLabelText('Chỗ trống 1'), 'falls')
    expect(s.at(-1)).toEqual({ gaps: { 1: 'falls' } })
    expect(screen.getByText(/The rain/)).toBeInTheDocument()
  })
  test('SHORT', async () => {
    const o = mount(q(1, 'GAP_FILL', { gaps: [{ id: '1', mode: 'TYPE', maxWords: 2 }] }, 'SHORT'))
    await userEvent.type(screen.getByRole('textbox'), 'Ann')
    expect(o.at(-1)).toEqual({ gaps: { 1: 'Ann' } })
  })

  test('TABLE 2 chỗ trống gắn đúng câu', async () => {
    const layout: GroupLayout = { kind: 'TABLE', title: 'Costs', header: ['Item', 'Price'], rows: [['Bus', '£{p1}'], ['Taxi', '{p2} per day']] }
    const get = mountLayout(layout, [slot(11, 'TABLE', 'p1'), slot(12, 'TABLE', 'p2')])
    expect(screen.getByRole('columnheader', { name: 'Price' })).toBeInTheDocument()
    const price = screen.getByLabelText('Câu 1')
    expect(price.closest('td')).toHaveTextContent('£')
    await userEvent.type(screen.getByLabelText('Câu 2'), '30')
    await userEvent.type(price, '5')
    expect(get()).toEqual({ 11: { value: '5' }, 12: { value: '30' } })
    expect(screen.getByLabelText('Câu 2').closest('td')).toHaveTextContent('per day')
  })

  test('TABLE: maxWords tính trên chữ đã bỏ dấu câu ở cuối', async () => {
    const layout: GroupLayout = { kind: 'TABLE', title: 'Costs', header: ['Item', 'Price'], rows: [['Bus', '{p1}']] }
    const get = mountLayout(layout, [slot(11, 'TABLE', 'p1', { maxWords: 1 })])
    const input = screen.getByLabelText('Câu 1')
    await userEvent.type(input, '30 .')
    expect(get()[11]).toEqual({ value: '30 .' })
    expect(input).not.toHaveAttribute('aria-invalid')
    await userEvent.clear(input)
    await userEvent.type(input, 'buy now')
    expect(input).toHaveAttribute('aria-invalid', 'true')
  })

  test('NOTE: ô nhập nằm trong html, thẻ không bị cắt', async () => {
    const layout: GroupLayout = { kind: 'NOTE', title: 'Notes', lines: [{ html: '<p>Opens at <b>{n1}</b> daily</p>' }] }
    const get = mountLayout(layout, [slot(1, 'NOTE', 'n1')])
    const input = screen.getByLabelText('Câu 1')
    expect(input.closest('b')).not.toBeNull()
    await userEvent.type(input, '9am')
    expect(get()[1]).toEqual({ value: '9am' })
  })

  test('FLOW và SUMMARY (TEXT)', async () => {
    mountLayout({ kind: 'FLOW', steps: ['Mix {a}', 'Bake'] }, [slot(1, 'FLOWCHART', 'a')])
    expect(screen.getByLabelText('Câu 1')).toBeInTheDocument()
    expect(screen.getByText('Bake')).toBeInTheDocument()
    document.body.innerHTML = ''
    const get = mountLayout({ kind: 'TEXT', html: '<p>The {x} was big.</p>' }, [slot(2, 'SUMMARY', 'x')])
    await userEvent.type(screen.getByLabelText('Câu 1'), 'dog')
    expect(get()[2]).toEqual({ value: 'dog' })
  })

  test('SUMMARY với hộp từ: hộp từ một lần, ô chọn từ trả {value} là id', async () => {
    const layout: GroupLayout = { kind: 'TEXT', html: '<p>A {w1} day</p>', bank: { words: [{ id: 'w-sun', text: 'sunny' }, { id: 'w-rain', text: 'rainy' }] } }
    const get = mountLayout(layout, [q(1, 'GAP_FILL', { slot: 'w1', mode: 'BANK' }, 'SUMMARY')])
    expect(screen.getByRole('list', { name: 'Hộp từ' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'rainy' }))
    expect(get()[1]).toEqual({ value: 'w-rain' })
  })

  test('một nhóm có câu gõ chữ lẫn câu chọn từ hộp: chỉ câu BANK dùng hộp từ', async () => {
    const layout: GroupLayout = { kind: 'TEXT', html: '<p>A {a} and {b}</p>', bank: { words: [{ id: 'w1', text: 'sunny' }] } }
    const get = mountLayout(layout, [slot(1, 'SUMMARY', 'a'), q(2, 'GAP_FILL', { slot: 'b', mode: 'BANK' }, 'SUMMARY')])
    await userEvent.type(screen.getByLabelText('Câu 1'), 'x')
    await userEvent.click(screen.getByRole('button', { name: 'sunny' }))
    expect(get()).toEqual({ 1: { value: 'x' }, 2: { value: 'w1' } })
  })

  test('DIAGRAM: điểm đặt theo % và có số, ô nhập theo câu', async () => {
    const layout: GroupLayout = { kind: 'DIAGRAM', title: 'Engine', image: { url: '/d.png', width: 400, height: 300 }, points: [{ slot: 'd1', x: 25, y: 40 }] }
    const get = mountLayout(layout, [slot(1, 'DIAGRAM', 'd1', { description: 'The pump' })])
    expect(screen.getByRole('img', { name: 'Engine' })).toHaveAttribute('src', '/d.png')
    const marker = document.querySelector('span[style]') as HTMLElement
    expect(marker.style.left).toBe('25%')
    expect(marker.style.top).toBe('40%')
    expect(screen.getByText('The pump')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Câu 1'), 'valve')
    expect(get()[1]).toEqual({ value: 'valve' })
  })

  test('OPTIONS display GRID dựng bảng, mặc định là danh sách', () => {
    const options = [{ id: 'A', text: 'x' }, { id: 'B', text: 'y' }]
    const { unmount } = render(<LayoutHead layout={{ kind: 'OPTIONS', options, display: 'GRID' }} />)
    expect(screen.getByRole('table')).toBeInTheDocument()
    expect(screen.getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['A', 'B'])
    unmount()
    render(<LayoutHead layout={{ kind: 'OPTIONS', options }} />)
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  test('MAP ảnh in sẵn chữ (D-218): hiện ảnh, không vẽ đè nhãn', () => {
    render(<LayoutHead layout={{ kind: 'MAP', title: 'Town', image: { url: '/m.png', width: 10, height: 10 }, points: [{ id: 'A' }, { id: 'B' }] }} />)
    expect(screen.getByRole('img', { name: 'Town' })).toBeInTheDocument()
    expect(screen.queryByText('A')).toBeNull()
  })

  test('MAP: bản đồ có điểm A theo %', () => {
    render(<LayoutHead layout={{ kind: 'MAP', title: 'Town', image: { url: '/m.png', width: 10, height: 10 }, points: [{ id: 'A', x: 10, y: 90 }] }} />)
    expect(screen.getByRole('img', { name: 'Town' })).toBeInTheDocument()
    expect((document.querySelector('span[style]') as HTMLElement).style.left).toBe('10%')
  })
})

describe('D-154 màn kết quả', () => {
  const opts: GroupLayout = { kind: 'OPTIONS', options: [{ id: 'ii', text: 'Decline' }] }
  test('hiện chữ của đáp án đúng và câu trả lời', () => {
    expect(describeAnswer(q(1, 'MATCH', { item: 'x' }, 'MATCH_HEADINGS'), { value: 'ii' }, undefined, opts)).toBe('ii. Decline')
    const bankQ = q(1, 'GAP_FILL', { slot: 's', mode: 'BANK' }, 'SUMMARY')
    expect(describeAnswer(bankQ, { value: 'w1' }, undefined, { kind: 'TEXT', html: '', bank: { words: [{ id: 'w1', text: 'sunny' }] } })).toBe('sunny')
    expect(describeAnswer(slot(1, 'TABLE', 's'), { accepted: ['30', 'thirty'] })).toBe('30 / thirty')
    expect(describeAnswer(slot(1, 'TABLE', 's'), { value: 'abc' })).toBe('abc')
    expect(describeAnswer(q(1, 'TRUE_FALSE', {}, 'TFNG'), { value: 'NOT_GIVEN' })).toBe('Not given')
    expect(describeAnswer(q(1, 'MATCH', { item: 'x' }, 'MAP'), { value: 'B' }, undefined, { kind: 'MAP', points: [{ id: 'B', x: 0, y: 0 }] })).toBe('B')
    expect(describeAnswer(dict(5), { gaps: { 1: { accepted: ['Hello there'] } } })).toBe('Hello there')
    const lo = q(1, 'ORDER', { join: 'NONE', units: [{ id: 'a', text: 'c' }, { id: 'b', text: 'a' }, { id: 'c', text: 't' }] })
    expect(describeAnswer(lo, { accepted: ['cat'] })).toBe('cat')
    expect(describeAnswer(lo, { order: ['a', 'b', 'c'] })).toBe('cat')
  })
})
