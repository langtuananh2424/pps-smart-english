import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { SpeakingReflexEditor } from './speakingReflexForm'
import type { Draft } from '../types'

const draft = (payload: object) => ({ type: 'SPEAKING_REFLEX', payload, answerKey: {}, choices: [] }) as unknown as Draft
const show = (payload: object, patch = vi.fn()) => {
  render(<SpeakingReflexEditor draft={draft(payload)} patch={patch} errors={{}} elements={[]} layout={null} />)
  return patch
}

test('nhập câu hỏi và thời gian lưu vào payload; để trống thời gian thì bỏ khỏi payload', async () => {
  const patch = show({ prompt: 'a', maxSeconds: 20 })
  await userEvent.type(screen.getByLabelText(/Câu hỏi/), 'b')
  expect(patch).toHaveBeenLastCalledWith({ payload: { prompt: 'ab', maxSeconds: 20 } })
  await userEvent.clear(screen.getByLabelText(/Thời gian trả lời/))
  expect(patch).toHaveBeenLastCalledWith({ payload: { prompt: 'a' } })
})

test('gỡ audio đã gắn', async () => {
  const patch = show({ prompt: 'a', audioAssetId: 7 })
  await userEvent.click(screen.getByRole('button', { name: 'Gỡ audio' }))
  expect(patch).toHaveBeenLastCalledWith({ payload: { prompt: 'a' } })
})
