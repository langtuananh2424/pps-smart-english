import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import type { Draft } from '../types'
import { emptyDraft } from '../draft'
import { REGISTRY } from './registry'

// Tester PR 5 D-202: OrderEditor khi sửa câu có sẵn.
let last: Draft
function Harness({ initial }: { initial: Draft }) {
  const [draft, setDraft] = useState(initial)
  last = draft
  const { Editor } = REGISTRY.ORDER
  return <Editor draft={draft} patch={(p) => setDraft((d) => ({ ...d, ...p }))} errors={{}} elements={[]} layout={null} ielts />
}

describe('OrderEditor sửa câu xếp từ đã lưu', () => {
  // LỖI (trung bình, có từ BuildEditor cũ): câu nhập file và câu GRAMMAR_BUILD đã chuyển đổi lưu khối theo thứ tự đã xáo, còn form coi
  // thứ tự danh sách là thứ tự đúng. Sửa chính tả một khối thì accepted bị viết lại theo thứ tự xáo: đáp án bị đổi im lặng.
  test('sửa chữ một khối không đổi thứ tự của đáp án', async () => {
    const initial: Draft = {
      ...emptyDraft('ORDER'),
      payload: { join: 'SPACE', units: [{ id: 'u2', text: 'was built' }, { id: 'u1', text: 'The bridge' }, { id: 'u3', text: 'by workrs' }] },
      answerKey: { accepted: ['The bridge was built by workrs'] },
    }
    render(<Harness initial={initial} />)
    const third = screen.getByLabelText('Khối 3')
    await userEvent.clear(third)
    await userEvent.type(third, 'by workers')
    expect(last.answerKey).toEqual({ accepted: ['The bridge was built by workers'] })
  })

  test('đổi Kiểu xếp làm lại dữ liệu từ đầu', async () => {
    render(<Harness initial={emptyDraft('ORDER')} />)
    await userEvent.selectOptions(screen.getByLabelText('Kiểu xếp'), 'NONE')
    expect(last.payload).toEqual({ units: [], join: 'NONE' })
    await userEvent.selectOptions(screen.getByLabelText('Kiểu xếp'), 'SPACE')
    expect(last.payload.join).toBe('SPACE')
    expect(last.payload.units).toHaveLength(2)
  })
})
