import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { PronounceWordEditor } from './pronounceWordForm'
import { REGISTRY } from './registry'
import type { Draft } from '../types'

const draft = (payload: object) => ({ type: 'PRONOUNCE_WORD', payload, answerKey: {}, choices: [] }) as unknown as Draft
const show = (payload: object, patch = vi.fn()) => {
  render(<PronounceWordEditor draft={draft(payload)} patch={patch} errors={{}} elements={[]} layout={null} />)
  return patch
}

test('D-240: dạng mới có biểu mẫu và dữ liệu rỗng không có đáp án', () => {
  expect(REGISTRY.PRONOUNCE_WORD.empty()).toEqual({ variant: null, payload: { word: '' }, answerKey: {}, choices: [] })
})

test('đổi từ thì bỏ chuỗi âm cũ để máy chủ tra lại CMUdict', async () => {
  const patch = show({ word: 'ca', phones: 'K AE' })
  await userEvent.type(screen.getByLabelText('Từ cần đọc'), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})

test('nhập chuỗi âm thì viết hoa; xóa trắng thì bỏ khỏi payload', async () => {
  const patch = show({ word: 'cat', phones: 'K AE ' })
  await userEvent.type(screen.getByLabelText(/Phiên âm/), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat', phones: 'K AE T' } })
  await userEvent.clear(screen.getByLabelText(/Phiên âm/))
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})
