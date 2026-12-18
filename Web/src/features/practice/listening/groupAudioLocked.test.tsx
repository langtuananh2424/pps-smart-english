import { act, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { json, mockApi } from '../../../testUtils'
import type { BankGroup, PlaybackMode } from '../types'
import { GroupAudio } from './GroupAudio'

// FR-EX-10, D-191: Luyện ép (LOCKED) và Thi (EXAM) không có cách tua hay đổi tốc độ, kể cả bằng bàn phím khi đang phát.
const group: BankGroup = { id: 4, title: 'Part 1', instruction: null, passageHtml: null, sortOrder: 1, hasAudio: true, audioDurationMs: 60_000 }
let audios: HTMLMediaElement[] = []
beforeEach(() => {
  audios = []
  vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(function (this: HTMLMediaElement) {
    audios.push(this)
    this.dispatchEvent(new Event('play'))
    return Promise.resolve()
  })
  vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
})
afterEach(() => vi.restoreAllMocks())

describe.each<PlaybackMode>(['LOCKED', 'EXAM'])('GroupAudio %s', (mode) => {
  test('đang phát: không có điều khiển tua/tốc độ, phím trên thanh tiến độ không đổi vị trí, tốc độ luôn 1x', async () => {
    mockApi({ '/api/attempts/9/groups/4/play': () => json(200, { playbackMode: mode, playNo: 1, playLimit: 2, remaining: 1, url: 'u', expiresAt: 'x' }) })
    const { container } = render(<GroupAudio attemptId={9} group={group} mode={mode} defaultLimit={2} />)
    if (mode === 'LOCKED') await userEvent.click(screen.getByRole('button', { name: 'Phát' }))
    await screen.findByText('Còn 1 lần nghe')
    const a = audios.at(-1)!
    expect(a.playbackRate).toBe(1)
    a.currentTime = 10
    act(() => void a.dispatchEvent(new Event('timeupdate')))

    expect(screen.queryByRole('slider')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /5 giây|Tốc độ/ })).not.toBeInTheDocument()
    expect(container.querySelector('audio[controls], video[controls]')).toBeNull()
    const bar = screen.getByRole('progressbar', { name: 'Tiến độ audio' })
    expect(bar).not.toHaveAttribute('tabindex')
    for (const key of ['ArrowRight', 'ArrowLeft', 'End', 'Home', 'PageUp']) fireEvent.keyDown(bar, { key })
    fireEvent.click(bar, { clientX: 500 })
    await userEvent.keyboard('{ArrowRight}{End}')
    expect(a.currentTime).toBe(10)
    expect(a.playbackRate).toBe(1)
    // đang phát thì nút Phát/Dừng khóa: không tạm dừng để "nghe lại từng đoạn"
    expect(screen.getByRole('button', { name: 'Tạm dừng' })).toBeDisabled()
  })
})
