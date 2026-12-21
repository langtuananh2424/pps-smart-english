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
  const patch = show({ word: 'ca', phones: 'K AE', stressedPhones: 'K AE1' })
  await userEvent.type(screen.getByLabelText('Từ cần đọc'), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})

test('nhập chuỗi âm thì viết hoa; xóa trắng thì bỏ khỏi payload', async () => {
  const patch = show({ word: 'cat', phones: 'K AE ' })
  await userEvent.type(screen.getByLabelText(/Chuỗi âm chấm điểm/), 't')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat', phones: 'K AE T' } })
  await userEvent.clear(screen.getByLabelText(/Chuỗi âm chấm điểm/))
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'cat' } })
})

test('D-241: cạnh ô ARPAbet xem trước IPA; sửa chuỗi âm thì bỏ bản có dấu nhấn cũ', async () => {
  const patch = show({ word: 'hello', phones: 'HH AH L OW', stressedPhones: 'HH AH0 L OW1' })
  expect(screen.getByText('IPA học viên thấy: /həˈloʊ/')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText(/Chuỗi âm chấm điểm/), ' ')
  expect(patch).toHaveBeenLastCalledWith({ payload: { word: 'hello', phones: 'HH AH L OW ' } })
})

test('D-241: gõ số dấu nhấn thì IPA có ˈ', () => {
  show({ word: 'about', phones: 'AH0 B AW1 T' })
  expect(screen.getByText('IPA học viên thấy: /əˈbaʊt/')).toBeInTheDocument()
})

test('D-241: chuỗi âm sai thì không dựng IPA', () => {
  show({ word: 'cat', phones: 'K QQ T' })
  expect(screen.getByText('Chuỗi âm chưa hợp lệ nên chưa dựng được IPA')).toBeInTheDocument()
})
