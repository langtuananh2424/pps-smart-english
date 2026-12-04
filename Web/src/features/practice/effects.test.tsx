import { afterEach, describe, expect, it } from 'vitest'
import { isSfxMuted, playSfx, setSfxMuted } from './sfx'

describe('practice sfx', () => {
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
})
