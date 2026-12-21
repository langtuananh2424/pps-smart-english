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

test('đổi từ thì bỏ chuỗi âm cũ để máy chủ tra lại từ điển', async () => {
  const patch = show({ word: 'ca', phones: 'k æ', stressedPhones: 'K AE1' })
  await userEvent.type(screen.getByLabelText('Từ cần đọc'), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})

test('D-242: nhập chuỗi âm IPA giữ nguyên chữ; xóa trắng thì bỏ khỏi payload', async () => {
  const patch = show({ word: 'cat', phones: 'k æ ' })
  await userEvent.type(screen.getByLabelText(/Chuỗi âm chấm điểm/), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat', phones: 'k æ t' } })
  await userEvent.clear(screen.getByLabelText(/Chuỗi âm chấm điểm/))
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})

test('D-241: chuỗi đã lưu thì xem trước IPA học viên thấy; sửa chuỗi âm thì bỏ bản có dấu nhấn cũ', async () => {
  const patch = show({ word: 'hello', phones: 'h ə l oʊ', stressedPhones: 'HH AH0 L OW1' })
  expect(screen.getByText('IPA học viên thấy: /həˈloʊ/')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText(/Chuỗi âm chấm điểm/), ' ')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'hello', phones: 'h ə l oʊ ' } })
})

test('D-242: gõ mới thì liệt kê âm chấm điểm', () => {
  show({ word: 'about', phones: 'ɐ b aʊ t' })
  expect(screen.getByText('Âm chấm điểm: ɐ · b · aʊ · t')).toBeInTheDocument()
})

test('D-242: âm ngoài bộ âm của mô hình thì báo âm đó', () => {
  show({ word: 'cat', phones: 'K QQ t' })
  expect(screen.getByText('Âm không có trong bộ âm của mô hình: K, QQ')).toBeInTheDocument()
})
