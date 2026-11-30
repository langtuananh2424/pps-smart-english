import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'
import { PlayHeader } from './PlayHeader'
import { isSfxMuted, playSfx, setSfxMuted } from './sfx'

describe('practice sfx & header toggle', () => {
  afterEach(() => {
    setSfxMuted(false)
  })

  it('lưu trạng thái tắt/bật âm thanh và gọi playSfx an toàn khi thiếu AudioContext', () => {
    expect(isSfxMuted()).toBe(false)
    setSfxMuted(true)
    expect(isSfxMuted()).toBe(true)
    expect(() => playSfx('pop')).not.toThrow()
    expect(() => playSfx('correct')).not.toThrow()
    expect(() => playSfx('wrong')).not.toThrow()
    expect(() => playSfx('complete')).not.toThrow()
  })

  it('hiện nút tắt/bật âm thanh khi showSfx=true và ẩn khi showSfx=false', async () => {
    const user = userEvent.setup()
    const { rerender } = render(
      <MemoryRouter>
        <PlayHeader title="Bài tập" secondsLeft={null} draft="idle" canPause={false} paused={false} onPause={() => {}} showSfx={false} />
      </MemoryRouter>,
    )
    expect(screen.queryByRole('button', { name: /âm thanh hiệu ứng/i })).not.toBeInTheDocument()

    rerender(
      <MemoryRouter>
        <PlayHeader title="Bài tập" secondsLeft={null} draft="idle" canPause={false} paused={false} onPause={() => {}} showSfx />
      </MemoryRouter>,
    )
    const btn = screen.getByRole('button', { name: 'Tắt âm thanh hiệu ứng' })
    expect(btn).toHaveAttribute('aria-pressed', 'true')

    await user.click(btn)
    expect(isSfxMuted()).toBe(true)
    expect(screen.getByRole('button', { name: 'Bật âm thanh hiệu ứng' })).toHaveAttribute('aria-pressed', 'false')
  })
})
