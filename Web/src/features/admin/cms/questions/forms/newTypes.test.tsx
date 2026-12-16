import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { emptyDraft, toRequest } from '../draft'
import type { BankView, Draft, Obj, QuestionType } from '../types'
import { REGISTRY } from './registry'

const bank = { purpose: 'COURSE' } as BankView
let last: Draft

// Dựng đúng biểu mẫu của kiểu và ghi lại bản nháp để so với đặc tả backend (question-types-d154.md).
function Harness({ type, layout = null }: { type: QuestionType; layout?: Obj | null }) {
  const [draft, setDraft] = useState(() => emptyDraft(type))
  last = draft
  const { Editor } = REGISTRY[type]
  return <Editor draft={draft} patch={(p) => setDraft((d) => ({ ...d, ...p }))} errors={{}} elements={[]} layout={layout} ielts />
}
const body = () => toRequest(last, bank)
const setup = (type: QuestionType, layout?: Obj | null) => render(<Harness type={type} layout={layout} />)

const FORM = { kind: 'FORM', rows: [{ label: 'Name', slot: 'q1' }, { label: 'Phone', value: '0123' }, { label: 'City', slot: 'q2' }] }
const OPTIONS = { kind: 'OPTIONS', options: [{ id: 'i', text: 'Heading one' }, { id: 'ii', text: 'Heading two' }], reuse: false }

describe('ORDER xếp chữ cái', () => {
  test('nhập từ sinh khối chữ khớp answerKey; Xáo và đổi thứ tự giữ nguyên tập chữ', async () => {
    setup('ORDER')
    await userEvent.selectOptions(screen.getByLabelText('Kiểu xếp'), 'NONE')
    await userEvent.type(screen.getByLabelText('Từ đúng'), 'cat')
    const sorted = () => (last.payload.units as { text: string }[]).map((l) => l.text).sort().join('')
    expect(body().answerKey).toEqual({ accepted: ['cat'] })
    expect((body().payload as Obj).units).toHaveLength(3)
    expect((body().payload as Obj).join).toBe('NONE')
    expect(sorted()).toBe('act')
    expect(new Set((last.payload.units as { id: string }[]).map((l) => l.id)).size).toBe(3)
    await userEvent.click(screen.getByRole('button', { name: 'Xáo' }))
    expect(sorted()).toBe('act')
    const first = last.payload.units[0].text
    await userEvent.click(screen.getByRole('button', { name: 'Đưa khối 1 sang phải' }))
    expect(last.payload.units[1].text).toBe(first)
    expect(sorted()).toBe('act')
  })
})

describe('ORDER xếp từ', () => {
  test('Tách khối từ câu đúng ghi units và accepted', async () => {
    setup('ORDER')
    await userEvent.type(screen.getByLabelText('Câu đúng (để tách khối nhanh)'), 'She runs fast')
    await userEvent.click(screen.getByRole('button', { name: 'Tách khối' }))
    expect(body().payload).toEqual({ join: 'SPACE', units: [{ id: 'u1', text: 'She' }, { id: 'u2', text: 'runs' }, { id: 'u3', text: 'fast' }] })
    expect(body().answerKey).toEqual({ accepted: ['She runs fast'] })
  })
})

describe('GAP_FILL', () => {
  const variant = (v: string) => userEvent.selectOptions(screen.getByLabelText('Biến thể'), v)

  test('mặc định Cách A: một chỗ trống gõ chữ, không có text', async () => {
    setup('GAP_FILL')
    await userEvent.type(screen.getByLabelText('Đáp án chấp nhận'), 'ice cream{enter}gelato')
    await userEvent.type(screen.getByLabelText('Số từ tối đa (không bắt buộc)'), '2')
    expect(body()).toMatchObject({
      type: 'GAP_FILL', variant: null,
      payload: { gaps: [{ id: '1', mode: 'TYPE', maxWords: 2 }] },
      answerKey: { gaps: { 1: { accepted: ['ice cream', 'gelato'] } } },
    })
    expect(body().payload).not.toHaveProperty('text')
  })

  test('DICTATION: Cách A, không có text', async () => {
    setup('GAP_FILL')
    await variant('DICTATION')
    await userEvent.type(screen.getByLabelText('Đáp án chấp nhận'), 'He goes to school.')
    expect(body()).toMatchObject({ variant: 'DICTATION', payload: { gaps: [{ id: '1', mode: 'TYPE' }] }, answerKey: { gaps: { 1: { accepted: ['He goes to school.'] } } } })
    expect(screen.queryByLabelText('Văn bản')).not.toBeInTheDocument()
  })

  test('text có {id}: sinh chỗ trống, giữ đáp án chỗ còn lại, tên chỗ trống tùy chọn', async () => {
    setup('GAP_FILL')
    await userEvent.type(screen.getByLabelText('Văn bản'), 'I {{1} home {{2} it rained.')
    expect(body().payload).toMatchObject({ text: 'I {1} home {2} it rained.', gaps: [{ id: '1', mode: 'TYPE' }, { id: '2', mode: 'TYPE' }] })
    await userEvent.type(screen.getByLabelText('Đáp án chấp nhận', { selector: '#gf-acc-2' }), 'because')
    await userEvent.type(screen.getByLabelText('Tên chỗ trống {2}'), 'Từ nối')
    expect(body()).toMatchObject({ payload: { gaps: [{ id: '1' }, { id: '2', label: 'Từ nối' }] }, answerKey: { gaps: { 2: { accepted: ['because'] } } } })
  })

  test('chỗ trống BANK sinh hộp từ, đáp án là id; bỏ BANK thì xóa hộp từ', async () => {
    setup('GAP_FILL')
    await userEvent.type(screen.getByLabelText('Văn bản'), 'The {{1} sat.')
    await userEvent.selectOptions(screen.getByLabelText('Học viên trả lời bằng cách'), 'BANK')
    await userEvent.type(screen.getByLabelText('Hộp từ 1'), 'cat')
    await userEvent.type(screen.getByLabelText('Hộp từ 2'), 'dog')
    await userEvent.selectOptions(screen.getByLabelText('Từ đúng trong hộp từ'), 'w2')
    expect(body()).toMatchObject({
      payload: { gaps: [{ id: '1', mode: 'BANK' }], bank: { words: [{ id: 'w1', text: 'cat' }, { id: 'w2', text: 'dog' }], reuse: false } },
      answerKey: { gaps: { 1: { option: 'w2' } } },
    })
    await userEvent.selectOptions(screen.getByLabelText('Học viên trả lời bằng cách'), 'TYPE')
    expect(body().payload).not.toHaveProperty('bank')
  })

  test('chỗ trống SELECT: lựa chọn riêng và đáp án là id', async () => {
    setup('GAP_FILL')
    await userEvent.type(screen.getByLabelText('Văn bản'), 'I {{1} home.')
    await userEvent.selectOptions(screen.getByLabelText('Học viên trả lời bằng cách'), 'SELECT')
    await userEvent.type(screen.getByLabelText('Lựa chọn 1'), 'went')
    await userEvent.type(screen.getByLabelText('Lựa chọn 2'), 'go')
    await userEvent.selectOptions(screen.getByLabelText('Đáp án đúng'), 'o1')
    expect(body()).toMatchObject({ payload: { gaps: [{ id: '1', mode: 'SELECT', options: [{ id: 'o1', text: 'went' }, { id: 'o2', text: 'go' }] }] }, answerKey: { gaps: { 1: { option: 'o1' } } } })
  })

  test('FORM: Cách B, slot chọn từ danh sách chỗ trống của phiếu', async () => {
    setup('GAP_FILL', FORM)
    await variant('FORM')
    const slot = screen.getByLabelText('Chỗ trống của câu')
    expect(Array.from((slot as HTMLSelectElement).options).map((o) => o.value)).toEqual(['', 'q1', 'q2'])
    await userEvent.selectOptions(slot, 'q2')
    await userEvent.type(screen.getByLabelText('Đáp án chấp nhận'), 'London')
    expect(body()).toMatchObject({ variant: 'FORM', payload: { slot: 'q2', mode: 'TYPE' }, answerKey: { accepted: ['London'] } })
  })

  test('DIAGRAM: slot từ các điểm của sơ đồ và mô tả', async () => {
    setup('GAP_FILL', { kind: 'DIAGRAM', assetId: 1, points: [{ slot: 'd1', x: 1, y: 2 }] })
    await variant('DIAGRAM')
    await userEvent.selectOptions(screen.getByLabelText('Chỗ trống của câu'), 'd1')
    await userEvent.type(screen.getByLabelText('Mô tả vị trí nhãn'), 'top left valve')
    await userEvent.type(screen.getByLabelText('Đáp án chấp nhận'), 'valve')
    expect(body().payload).toEqual({ slot: 'd1', mode: 'TYPE', description: 'top left valve' })
  })

  test('SUMMARY với hộp từ của nhóm: slot và đáp án là id từ', async () => {
    setup('GAP_FILL', { kind: 'TEXT', html: '<p>The {s1} was {s2}.</p>', bank: { words: [{ id: 'w1', text: 'river' }, { id: 'w2', text: 'wide' }], reuse: false } })
    await variant('SUMMARY')
    await userEvent.selectOptions(screen.getByLabelText('Chỗ trống của câu'), 's2')
    await userEvent.selectOptions(screen.getByLabelText('Học viên trả lời bằng cách'), 'BANK')
    await userEvent.selectOptions(screen.getByLabelText('Từ đúng trong hộp từ của nhóm'), 'w2')
    expect(body()).toMatchObject({ variant: 'SUMMARY', payload: { slot: 's2', mode: 'BANK' }, answerKey: { option: 'w2' } })
  })

  test('đổi biến thể sang cách khác thì đặt lại dữ liệu; TABLE đọc {slot} trong các ô', async () => {
    setup('GAP_FILL', { kind: 'TABLE', header: ['a', 'b'], rows: [['x {t1}', 'y'], ['{t2}', '']] })
    await variant('TABLE')
    expect(screen.getByRole('option', { name: 't2' })).toBeInTheDocument()
    await variant('SHORT')
    expect(body().payload).toEqual({ gaps: [{ id: '1', mode: 'TYPE' }] })
  })
})

describe('dạng chọn một giá trị', () => {
  test('TFNG mặc định TRUE, đổi sang NOT_GIVEN', async () => {
    setup('TRUE_FALSE')
    await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'TFNG')
    await userEvent.type(screen.getByLabelText('Phát biểu'), 'The tower is old.')
    expect(body()).toMatchObject({ payload: { statement: 'The tower is old.' }, answerKey: { value: 'TRUE' } })
    await userEvent.selectOptions(screen.getByLabelText('Đáp án đúng'), 'NOT_GIVEN')
    expect(body().answerKey).toEqual({ value: 'NOT_GIVEN' })
  })

  test('YNNG dùng YES/NO/NOT_GIVEN', async () => {
    setup('TRUE_FALSE')
    await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'YNNG')
    await userEvent.selectOptions(screen.getByLabelText('Đáp án đúng'), 'NO')
    expect(body().answerKey).toEqual({ value: 'NO' })
  })

  test('MATCH_HEADINGS: item và option là id trong layout', async () => {
    setup('MATCH', OPTIONS)
    await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'MATCH_HEADINGS')
    await userEvent.type(screen.getByLabelText('Đoạn (ví dụ Paragraph B)'), 'Paragraph B')
    await userEvent.selectOptions(screen.getByLabelText('Đáp án đúng'), 'ii')
    expect(body()).toMatchObject({ variant: 'MATCH_HEADINGS', payload: { item: 'Paragraph B' }, answerKey: { option: 'ii' } })
  })

  test('MAP: item và option là nhãn điểm (points) trên bản đồ', async () => {
    setup('MATCH', { kind: 'MAP', assetId: 1, points: [{ id: 'A', x: 1, y: 1 }, { id: 'B', x: 2, y: 2 }] })
    await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'MAP')
    await userEvent.type(screen.getByLabelText('Tên địa điểm (ví dụ Café)'), 'Café')
    await userEvent.selectOptions(screen.getByLabelText('Đáp án đúng'), 'B')
    expect(body()).toMatchObject({ variant: 'MAP', payload: { item: 'Café' }, answerKey: { option: 'B' } })
  })

  test('MATCH không biến thể là Cách A: items, options, reuse; đổi sang biến thể thì đặt lại', async () => {
    setup('MATCH')
    expect(body()).toMatchObject({ variant: null, payload: { scoring: 'PARTIAL' }, answerKey: { matches: {} } })
    await userEvent.click(screen.getByRole('checkbox', { name: 'Một lựa chọn được dùng cho nhiều mục' }))
    expect(body().payload).toMatchObject({ reuse: true })
    await userEvent.selectOptions(screen.getByLabelText('Cách làm'), 'LINES')
    expect(body().payload).toMatchObject({ display: 'LINES' })
    await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'MATCH_INFO')
    expect(body()).toMatchObject({ variant: 'MATCH_INFO', payload: { item: '' }, answerKey: { option: '' } })
  })
})
