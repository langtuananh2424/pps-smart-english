import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { SettingsPage } from './SettingsPage'
import { settingsStore } from './settingsStore'

describe('SettingsPage & settingsStore', () => {
  beforeEach(() => {
    localStorage.clear()
    settingsStore.reset()
  })

  afterEach(() => {
    cleanup()
  })

  it('chuyển sang chủ đề Sổ tay không đổi kiểu Navbar và lưu CSS variables', () => {
    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

    fireEvent.click(screen.getByRole('button', { name: /Sổ tay Giấy sổ/i }))

    expect(settingsStore.getSnapshot().presetId).toBe('notebook')
    expect(settingsStore.getSnapshot().navbarMode).toBe('fixed')
    expect(settingsStore.getSnapshot().cardStyle).toBe('sticker')
    expect(document.documentElement.dataset.ppsCardStyle).toBe('sticker')
    expect(document.documentElement.style.getPropertyValue('--pps-bg-page')).toBe('#f0ede5')
    expect(document.documentElement.style.getPropertyValue('--pps-brand')).toBe('#373b76')
    expect(localStorage.getItem('pps-ui-settings-v1')).toContain('"notebook"')
  })

  it('chọn bộ màu có sẵn chỉ đổi màu sắc, giữ nguyên bố cục và navbar', () => {
    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Thanh nổi' }))
    fireEvent.click(screen.getByRole('button', { name: /Xanh lá Trắng ngà/i }))

    expect(settingsStore.getSnapshot().navbarMode).toBe('floating')
    expect(settingsStore.getSnapshot().texture).toBe('none')
    expect(document.documentElement.style.getPropertyValue('--pps-brand')).toBe('#15803d')
  })

  it('đổi chế độ thanh điều hướng, lưu bộ riêng và khôi phục mặc định', () => {
    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Bong bóng kéo thả' }))
    expect(settingsStore.getSnapshot().navbarMode).toBe('bubble')

    fireEvent.click(screen.getByRole('button', { name: '+ Lưu bộ riêng' }))
    fireEvent.change(screen.getByPlaceholderText(/Đặt tên bộ giao diện/i), {
      target: { value: 'Sổ tay của tôi' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }))

    expect(screen.getByRole('button', { name: '★ Sổ tay của tôi' })).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: 'Khôi phục mặc định' }))
    expect(settingsStore.getSnapshot().presetId).toBe('pps-default')
    expect(settingsStore.getSnapshot().navbarMode).toBe('fixed')
  })

  it('từ chối JSON lỗi khi import và giữ nguyên cấu hình hiện tại', () => {
    expect(settingsStore.importJson('{invalid')).toBe(false)
    expect(settingsStore.getSnapshot().presetId).toBe('pps-default')
  })

  it('đổi kiểu nút, hiệu ứng và màu nút cập nhật dataset và CSS variables', () => {
    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Viên thuốc & Kính mờ' }))
    fireEvent.click(screen.getByRole('button', { name: 'Nảy đàn hồi' }))
    settingsStore.updateButtonColors({ bg: '#2563eb', edge: '#1d4ed8' })

    expect(document.documentElement.dataset.ppsBtnStyle).toBe('pill-glass')
    for (const [name, value] of [['Phẳng', 'flat'], ['Viền nét', 'outline'], ['Nền nhạt', 'tint'], ['Khối đậm', 'block']]) {
      fireEvent.click(screen.getByRole('button', { name }))
      expect(document.documentElement.dataset.ppsBtnStyle).toBe(value)
    }
    expect(document.documentElement.dataset.ppsBtnEffect).toBe('bounce')
    for (const [name, value] of [['Tô màu', 'fill'], ['Lún xuống', 'press'], ['Tỏa sáng', 'glow']]) {
      fireEvent.click(screen.getByRole('button', { name }))
      expect(document.documentElement.dataset.ppsBtnEffect).toBe(value)
    }
    expect(document.documentElement.style.getPropertyValue('--pps-btn-bg')).toBe('#2563eb')
    expect(document.documentElement.style.getPropertyValue('--pps-btn-edge')).toBe('#1d4ed8')
  })

  it('cho phép chọn hướng lan hiệu ứng Ripple khi đổi bộ giao diện', () => {
    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Lan từ vị trí ngẫu nhiên' }))
    expect(settingsStore.getSnapshot().transitionOrigin).toBe('random')
  })
})
