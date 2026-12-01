import { useSyncExternalStore } from 'react'
import {
  BUILTIN_PRESETS,
  DEFAULT_UI_SETTINGS,
  FONT_STACKS,
  type ThemePresetId,
  type UiSettings,
} from './types'

const STORAGE_KEY = 'pps-ui-settings-v1'
const listeners = new Set<() => void>()

function loadFromStorage(): UiSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return DEFAULT_UI_SETTINGS
    const parsed = JSON.parse(raw) as Partial<UiSettings>
    return {
      ...DEFAULT_UI_SETTINGS,
      ...parsed,
      colors: { ...DEFAULT_UI_SETTINGS.colors, ...(parsed.colors ?? {}) },
      buttonColors: { ...DEFAULT_UI_SETTINGS.buttonColors, ...(parsed.buttonColors ?? {}) },
      bubblePos: { ...DEFAULT_UI_SETTINGS.bubblePos, ...(parsed.bubblePos ?? {}) },
      savedPresets: Array.isArray(parsed.savedPresets) ? parsed.savedPresets : [],
    }
  } catch {
    return DEFAULT_UI_SETTINGS
  }
}

let currentSettings: UiSettings = loadFromStorage()

function radiusValues(scale: UiSettings['radius']) {
  if (scale === 'square') return { sm: '6px', md: '8px', lg: '10px', xl: '14px' }
  if (scale === 'pill') return { sm: '16px', md: '22px', lg: '28px', xl: '36px' }
  return { sm: '12px', md: '16px', lg: '24px', xl: '32px' }
}

/** Đồng bộ toàn bộ token giao diện lên `:root` để đổi theme tức thì không cần reload. */
export function applyUiSettingsToDom(s: UiSettings) {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  const r = radiusValues(s.radius)

  root.style.setProperty('--pps-bg-page', s.colors.bgPage)
  root.style.setProperty('--pps-bg-surface', s.colors.bgSurface)
  root.style.setProperty('--pps-bg-subtle', s.colors.bgSubtle)
  root.style.setProperty('--pps-border', s.colors.border)
  root.style.setProperty('--pps-ink', s.colors.ink)
  root.style.setProperty('--pps-ink-secondary', s.colors.inkSecondary)
  root.style.setProperty('--pps-brand', s.colors.brand)
  root.style.setProperty('--pps-brand-strong', s.colors.brandStrong)
  root.style.setProperty('--pps-brand-soft', s.colors.brandSoft)

  root.style.setProperty('--pps-font-heading', FONT_STACKS[s.headingFont])
  root.style.setProperty('--pps-font-body', FONT_STACKS[s.bodyFont])
  root.style.setProperty('--pps-font-size', `${s.fontSize}px`)
  root.style.setProperty('--pps-lesson-font-size', `${s.lessonFontSize}px`)
  root.style.setProperty('--pps-line-height', String(s.lineHeight))

  root.style.setProperty('--pps-radius-sm', r.sm)
  root.style.setProperty('--pps-radius-md', r.md)
  root.style.setProperty('--pps-radius-lg', r.lg)
  root.style.setProperty('--pps-radius-xl', r.xl)

  root.style.setProperty(
    '--pps-max-width',
    s.maxWidth === 'full' ? '100%' : `${s.maxWidth}px`,
  )

  root.style.setProperty('--pps-btn-bg', s.buttonColors.bg)
  root.style.setProperty('--pps-btn-text', s.buttonColors.text)
  root.style.setProperty('--pps-btn-edge', s.buttonColors.edge)

  root.dataset.ppsTheme = s.presetId
  root.dataset.ppsTexture = s.texture
  root.dataset.ppsCardStyle = s.cardStyle
  root.dataset.ppsDensity = s.density
  root.dataset.ppsReduceMotion = s.reduceMotion ? '1' : '0'
  root.dataset.ppsBtnStyle = s.buttonStyle
  root.dataset.ppsBtnEffect = s.buttonEffect
  root.style.fontSize = `${s.fontSize}px`
}

function commit(next: UiSettings) {
  currentSettings = next
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
  } catch {
    /* localStorage bị chặn hoặc đầy; vẫn giữ trạng thái trong phiên */
  }
  applyUiSettingsToDom(next)
  listeners.forEach((fn) => fn())
}

export const settingsStore = {
  getSnapshot: () => currentSettings,
  subscribe: (fn: () => void) => {
    listeners.add(fn)
    return () => listeners.delete(fn)
  },
  update: (patch: Partial<UiSettings>) => {
    commit({ ...currentSettings, ...patch })
  },
  updateColors: (patch: Partial<UiSettings['colors']>) => {
    commit({
      ...currentSettings,
      presetId: 'custom',
      colors: { ...currentSettings.colors, ...patch },
    })
  },
  updateButtonColors: (patch: Partial<UiSettings['buttonColors']>) => {
    commit({
      ...currentSettings,
      buttonColors: { ...currentSettings.buttonColors, ...patch },
    })
  },
  applyColorPalette: (colors: UiSettings['colors']) => {
    commit({
      ...currentSettings,
      presetId: 'custom',
      colors: { ...colors },
      buttonColors: {
        ...currentSettings.buttonColors,
        bg: colors.brand,
        edge: colors.brandStrong,
      },
    })
  },
  applyBuiltinPreset: (id: Exclude<ThemePresetId, 'custom'>) => {
    const preset = BUILTIN_PRESETS.find((p) => p.id === id)
    if (!preset) return
    commit({
      ...currentSettings,
      presetId: preset.id,
      colors: { ...preset.colors },
      buttonColors: {
        bg: preset.colors.brand,
        text: '#ffffff',
        edge: preset.colors.brandStrong,
      },
      radius: preset.radius,
      texture: preset.texture,
      cardStyle: preset.cardStyle,
      headingFont: preset.headingFont,
      bodyFont: preset.bodyFont,
    })
  },
  saveCustomPreset: (name: string) => {
    const trimmed = name.trim()
    if (!trimmed) return
    const { savedPresets, bubblePos, ...rest } = currentSettings
    const nextPreset = {
      id: `user-${Date.now()}`,
      name: trimmed,
      settings: rest,
    }
    commit({
      ...currentSettings,
      savedPresets: [...savedPresets, nextPreset],
    })
  },
  applySavedPreset: (id: string) => {
    const found = currentSettings.savedPresets.find((p) => p.id === id)
    if (!found) return
    commit({
      ...currentSettings,
      ...found.settings,
      savedPresets: currentSettings.savedPresets,
      bubblePos: currentSettings.bubblePos,
    })
  },
  deleteSavedPreset: (id: string) => {
    commit({
      ...currentSettings,
      savedPresets: currentSettings.savedPresets.filter((p) => p.id !== id),
    })
  },
  exportJson: () => {
    const { savedPresets: _sp, ...exportable } = currentSettings
    return JSON.stringify(exportable, null, 2)
  },
  importJson: (raw: string): boolean => {
    try {
      const parsed = JSON.parse(raw) as Partial<UiSettings>
      if (!parsed || typeof parsed !== 'object' || !parsed.colors) return false
      commit({
        ...DEFAULT_UI_SETTINGS,
        ...parsed,
        colors: { ...DEFAULT_UI_SETTINGS.colors, ...parsed.colors },
        savedPresets: currentSettings.savedPresets,
      })
      return true
    } catch {
      return false
    }
  },
  reset: () => {
    commit({
      ...DEFAULT_UI_SETTINGS,
      savedPresets: currentSettings.savedPresets,
    })
  },
}

export function useUiSettings(): UiSettings {
  return useSyncExternalStore(settingsStore.subscribe, settingsStore.getSnapshot)
}
