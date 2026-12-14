import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { emptyDraft } from '../draft'
import type { Draft } from '../types'
import { REGISTRY } from './registry'

let last: Draft

function Harness() {
  const [draft, setDraft] = useState(() => emptyDraft('ORDER'))
  last = draft
  const { Editor } = REGISTRY.ORDER
  return <Editor draft={draft} patch={(p) => setDraft((d) => ({ ...d, ...p }))} errors={{}} elements={[]} layout={null} />
}

// D-154 (tester): payload.units của kiểu NONE do người soạn xáo sẵn, nên id khối chữ không được lộ thứ tự đúng.
describe('ORDER xếp chữ cái không lộ đáp án qua id', () => {
  test('xếp khối chữ theo id không ra từ đúng', async () => {
    render(<Harness />)
    await userEvent.selectOptions(screen.getByLabelText('Kiểu xếp'), 'NONE')
    await userEvent.type(screen.getByLabelText('Từ đúng'), 'keyboard')
    const letters = last.payload.units as { id: string; text: string }[]
    const num = (id: string) => Number(id.replace(/\D/g, ''))
    const byId = [...letters].sort((a, b) => num(a.id) - num(b.id) || a.id.localeCompare(b.id)).map((l) => l.text).join('')
    expect(letters.map((l) => l.text).join('')).not.toBe('keyboard') // đã xáo
    expect(byId).not.toBe('keyboard')
  })
})
