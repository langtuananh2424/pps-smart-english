import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { emptySpeaking, SpeakingEditor } from './speakingForm'
import type { Draft } from '../types'

const draftOf = (variant: string | null, payload: Record<string, unknown>) => ({ type: 'SPEAKING', variant, payload, answerKey: {}, choices: [] }) as unknown as Draft

test('payload rỗng theo từng biến thể', () => {
  expect(emptySpeaking(null).payload).toEqual({ part: 1, prompt: '' })
  expect(emptySpeaking('AFTER_AUDIO').payload).toEqual({ prompt: '' })
  expect(emptySpeaking('VIDEO_CUE').payload).toEqual({ prompt: '', cue: '' })
  expect(emptySpeaking('VIDEO_DISCUSS').payload).toEqual({ prompt: '', instruction: '' })
  expect(emptySpeaking('VIDEO_SHORT').payload).toEqual({ prompt: '' })
})

test('đổi biến thể làm lại payload và đặt variant', async () => {
  const patch = vi.fn()
  render(<SpeakingEditor draft={draftOf(null, { part: 1, prompt: 'x' })} patch={patch} errors={{}} elements={[]} layout={null} />)
  expect(screen.getByLabelText('Đề nói')).toBeInTheDocument() // nói tự do có Part
  await userEvent.selectOptions(screen.getByLabelText('Biến thể'), 'VIDEO_CUE')
  expect(patch).toHaveBeenLastCalledWith({ variant: 'VIDEO_CUE', answerKey: {}, payload: { prompt: '', cue: '' } })
})

test('mỗi biến thể dùng đúng biểu mẫu', () => {
  const props = { patch: vi.fn(), errors: {}, elements: [], layout: null }
  const { rerender } = render(<SpeakingEditor draft={draftOf('AFTER_AUDIO', { prompt: 'a' })} {...props} />)
  expect(screen.getByLabelText('Đề')).toBeInTheDocument()
  rerender(<SpeakingEditor draft={draftOf('VIDEO_DISCUSS', { prompt: 'a', instruction: 'i', at: 3 })} {...props} />)
  expect(screen.getByLabelText('Hướng dẫn thảo luận')).toBeInTheDocument()
  expect(screen.getByLabelText(/Mốc dừng/)).toBeInTheDocument()
})
