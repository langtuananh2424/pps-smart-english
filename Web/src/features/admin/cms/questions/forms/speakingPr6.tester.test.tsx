import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { isAiType, isReflexType } from '../../../../exercises/format'
import { labelOf } from '../../../../exercises/questionTypes'
import { QuestionBody } from '../QuestionBody'
import type { Draft } from '../types'
import { SpeakingEditor } from './speakingForm'

// Tester PR 6 (D-202): SPEAKING có biến thể; form CMS, nhãn và phân nhánh học viên theo type + variant.

const draftOf = (variant: string | null, payload: Record<string, unknown>) =>
  ({ type: 'SPEAKING', variant, payload, answerKey: {}, choices: [], media: [], promptHtml: '', instruction: '' }) as unknown as Draft

function Stateful({ initial }: { initial: Draft }) {
  const [d, setD] = useState(initial)
  return (
    <>
      <SpeakingEditor draft={d} patch={(o) => setD((x) => ({ ...x, ...o }) as Draft)} errors={{}} elements={[]} layout={null} />
      <output data-testid="payload">{JSON.stringify(d.payload)}</output>
    </>
  )
}

test('đổi giữa hai biến thể video: ô mốc hiển thị khớp payload (không giữ mốc cũ mà payload đã mất at)', async () => {
  render(<Stateful initial={draftOf('VIDEO_CUE', { at: 45, prompt: 'x', cue: 'c' })} />)
  expect(screen.getByLabelText(/Mốc dừng/)).toHaveValue('0:45')
  await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'VIDEO_DISCUSS')
  const payload = JSON.parse(screen.getByTestId('payload').textContent ?? '{}')
  const shown = (screen.getByLabelText(/Mốc dừng/) as HTMLInputElement).value
  // hoặc giữ at, hoặc xóa cả ô; không được ô ghi 0:45 trong khi payload không có at
  expect(shown === '' ? payload.at === undefined : payload.at === 45).toBe(true)
})

test('đổi biến thể nhiều lần: payload chỉ còn trường của biến thể cuối', async () => {
  render(<Stateful initial={draftOf(null, { part: 2, prompt: 'p', cueCard: ['a'] })} />)
  const sel = screen.getByLabelText('Biến thể')
  await userEvent.selectOptions(sel, 'VIDEO_CUE')
  await userEvent.selectOptions(sel, 'AFTER_AUDIO')
  expect(JSON.parse(screen.getByTestId('payload').textContent ?? '{}')).toEqual({ prompt: '' })
  await userEvent.selectOptions(sel, '')
  expect(JSON.parse(screen.getByTestId('payload').textContent ?? '{}')).toEqual({ part: 1, prompt: '' })
})

test('phân nhánh học viên theo type + variant', () => {
  expect(isReflexType('SPEAKING', 'VIDEO_SHORT')).toBe(true)
  expect(isReflexType('SPEAKING', 'VIDEO_PICTURE')).toBe(true)
  expect(isReflexType('SPEAKING', 'AFTER_AUDIO')).toBe(false)
  expect(isReflexType('SPEAKING', null)).toBe(false)
  expect(isReflexType('SPEAKING')).toBe(false)
  expect(isReflexType('GAP_FILL', 'VIDEO_SHORT')).toBe(false)
  expect(isReflexType('VIDEO_SHORT')).toBe(false) // tên kiểu cũ không còn
  expect(isAiType('SPEAKING')).toBe(true)
  expect(isAiType('LISTEN_RECORD')).toBe(false)
})

test('nhãn biến thể nói lấy từ nhãn kiểu cũ; kiểu khác không bị ảnh hưởng', () => {
  expect(labelOf('SPEAKING', 'AFTER_AUDIO')).toBe('Nghe rồi ghi âm câu trả lời')
  expect(labelOf('SPEAKING', 'VIDEO_CUE')).toBe('Video phản xạ · Cue card')
  expect(labelOf('SPEAKING', null)).toBe('Luyện nói')
  expect(labelOf('SPEAKING', 'TF')).toBe('Luyện nói')
  expect(labelOf('GAP_FILL', 'VIDEO_CUE')).toBe(labelOf('GAP_FILL'))
})

test('xem trước CMS câu nói có biến thể không hiện "Part" rỗng', () => {
  render(<QuestionBody d={draftOf('VIDEO_SHORT', { at: 5, prompt: 'Why?' })} elements={[]} />)
  expect(screen.getByText('Why?')).toBeInTheDocument()
  expect(screen.queryByText(/^Part\s*(undefined)?$/)).toBeNull()
})
