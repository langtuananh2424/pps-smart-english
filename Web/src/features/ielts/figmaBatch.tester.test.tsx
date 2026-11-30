import { act, render, screen } from '@testing-library/react'
import { PartNav } from './PartNav'
import type { Part } from './types'

// Tester đợt Figma #25: xoay điện thoại (dọc -> ngang) khi đang làm bài không được làm vỡ thanh câu.
type L = () => void
function liveMedia(width: number, height: number) {
  const size = { width, height }
  const listeners = new Map<string, Set<L>>()
  const matches = (q: string) =>
    q.includes('max-width: 767px') ? size.width <= 767 : q.includes('max-height: 500px') ? size.width > size.height && size.height <= 500 : false
  vi.stubGlobal('matchMedia', (q: string) => ({
    media: q,
    get matches() { return matches(q) },
    addEventListener: (_: string, f: L) => { if (!listeners.has(q)) listeners.set(q, new Set()); listeners.get(q)!.add(f) },
    removeEventListener: (_: string, f: L) => listeners.get(q)?.delete(f),
  }))
  return (w: number, h: number) => { size.width = w; size.height = h; listeners.forEach((s) => s.forEach((f) => f())) }
}

const parts = [{ key: 'g1', first: 0, questions: [{ id: 1 }, { id: 2 }] }] as unknown as Part[]
const nav = () => <PartNav skill="READING" parts={parts} currentId={1} states={{}} flaggedNow={false} onGo={() => {}} onFlag={() => {}} onSubmit={() => {}} disabled={false} />

afterEach(() => vi.unstubAllGlobals())

describe('PartNav khi xoay màn hình', () => {
  test('dọc 390x844 -> ngang 844x390: vẫn hiện thanh câu và nút Xem lại', () => {
    const resize = liveMedia(390, 844)
    render(nav())
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeInTheDocument()
    act(() => resize(844, 390))
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeInTheDocument()
  })

  test('desktop 1440x900 -> cửa sổ hẹp 700x900: đổi Nộp bài thành Xem lại, không lỗi', () => {
    const resize = liveMedia(1440, 900)
    render(nav())
    expect(screen.getByRole('button', { name: 'Nộp bài' })).toBeInTheDocument()
    act(() => resize(700, 900))
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeInTheDocument()
  })
})
