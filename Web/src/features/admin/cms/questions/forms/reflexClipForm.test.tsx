import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { vi } from 'vitest'
import type { Draft, GroupView } from '../types'
import { fmtMark, parseMark, ReflexClipEditor } from './reflexClipForm'

vi.mock('./ClipMarkPlayer', () => ({
  ClipMarkPlayer: ({ apiRef }: { apiRef: { current: unknown } }) => {
    apiRef.current = { now: () => 75.26, previewTo: vi.fn() }
    return <div aria-label="Video của bài" />
  },
}))

test('mốc dừng nhận phút:giây và số giây, lẻ tới 0,1 giây', () => {
  expect(parseMark('1:30.5')).toBe(90.5)
  expect(parseMark('90,5')).toBe(90.5)
  expect(parseMark('12')).toBe(12)
  expect(parseMark('1:75')).toBeNull()
  expect(parseMark('abc')).toBeNull()
  expect(fmtMark(90.5)).toBe('1:30.5')
  expect(fmtMark(5)).toBe('0:05.0')
})

test('Đặt mốc tại đây lấy giây đang phát của video bài', async () => {
  const group = { id: 1, videoYoutubeId: 'abc', videoUrl: null } as unknown as GroupView
  let last: Draft | null = null
  function Host() {
    const [d, setD] = useState({ type: 'REFLEX_CLIP', payload: { prompt: 'Q' } } as unknown as Draft)
    last = d
    return <ReflexClipEditor draft={d} patch={(p) => setD((x) => ({ ...x, ...p }) as Draft)} errors={{}} elements={[]} layout={null} group={group} />
  }
  render(<Host />)
  await userEvent.click(screen.getByRole('button', { name: 'Đặt mốc tại đây' }))
  expect(screen.getByLabelText(/Mốc dừng/)).toHaveValue('1:15.3')
  expect((last as unknown as Draft).payload.at).toBe(75.3)
})
