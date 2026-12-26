export type ThemePresetId = 'pps-default' | 'notebook' | 'dark-calm' | 'light-minimal' | 'custom'
export type NavbarMode = 'fixed' | 'floating' | 'compact' | 'bubble' | 'bookmark'
export type NavbarPosition = 'left' | 'right' | 'top'
export type DensityMode = 'comfortable' | 'normal' | 'compact'
export type RadiusScale = 'square' | 'soft' | 'pill'
export type ContentWidth = '1200' | '1440' | 'full'
export type PaperTexture = 'none' | 'dots' | 'lined' | 'grid'
export type CardStyle = 'default' | 'sticker'
export type FontChoice = 'nunito' | 'lora' | 'plus-jakarta' | 'inter'
export type ButtonStyle = 'tactile-3d' | 'soft-glow' | 'pill-glass' | 'flat' | 'outline' | 'tint' | 'block'
export type ButtonEffect = 'sheen' | 'lift' | 'bounce' | 'fill' | 'press' | 'glow' | 'none'
export type TransitionOrigin = 'click' | 'corner' | 'random' | 'none'

export interface ButtonColors {
  bg: string
  text: string
  edge: string
}

export interface ThemeColors {
  bgPage: string
  bgSurface: string
  bgSubtle: string
  border: string
  ink: string
  inkSecondary: string
  brand: string
  brandStrong: string
  brandSoft: string
}

export interface SavedPreset {
  id: string
  name: string
  settings: Omit<UiSettings, 'savedPresets' | 'bubblePos'>
}

export interface UiSettings {
  presetId: ThemePresetId
  colors: ThemeColors
  navbarMode: NavbarMode
  navbarPosition: NavbarPosition
  density: DensityMode
  radius: RadiusScale
  maxWidth: ContentWidth
  texture: PaperTexture
  cardStyle: CardStyle
  headingFont: FontChoice
  bodyFont: FontChoice
  fontSize: 14 | 16 | 18
  lessonFontSize: 16 | 18 | 20
  lineHeight: 1.4 | 1.6 | 1.8
  reduceMotion: boolean
  hideCamInPractice: boolean
  soundEnabled: boolean
  soundVolume: number
  buttonStyle: ButtonStyle
  buttonEffect: ButtonEffect
  buttonColors: ButtonColors
  transitionOrigin: TransitionOrigin
  bubblePos: { x: number; y: number }
  savedPresets: SavedPreset[]
}

export interface PresetDefinition {
  id: Exclude<ThemePresetId, 'custom'>
  name: string
  desc: string
  colors: ThemeColors
  radius: RadiusScale
  texture: PaperTexture
  cardStyle: CardStyle
  headingFont: FontChoice
  bodyFont: FontChoice
}

export const BUILTIN_PRESETS: PresetDefinition[] = [
  {
    id: 'pps-default',
    name: 'Mặc định PPS',
    desc: 'Kem ấm · Cam · Nunito',
    colors: {
      bgPage: '#fff8f1',
      bgSurface: '#ffffff',
      bgSubtle: '#fff1e6',
      border: '#efe3d8',
      ink: '#1f2433',
      inkSecondary: '#5b6170',
      brand: '#e8590c',
      brandStrong: '#c2410c',
      brandSoft: '#fff1e6',
    },
    radius: 'soft',
    texture: 'none',
    cardStyle: 'default',
    headingFont: 'nunito',
    bodyFont: 'nunito',
  },
  {
    id: 'notebook',
    name: 'Sổ tay',
    desc: 'Giấy sổ · Chàm · Viền kẻ',
    colors: {
      bgPage: '#f0ede5',
      bgSurface: '#fbf8f0',
      bgSubtle: '#f5f1e6',
      border: '#ded5c3',
      ink: '#23283b',
      inkSecondary: '#54586c',
      brand: '#373b76',
      brandStrong: '#282b59',
      brandSoft: '#eaebf7',
    },
    radius: 'square',
    texture: 'dots',
    cardStyle: 'sticker',
    headingFont: 'lora',
    bodyFont: 'nunito',
  },
  {
    id: 'dark-calm',
    name: 'Tập trung (Tối dịu)',
    desc: 'Nền tối dịu · Giảm chói',
    colors: {
      bgPage: '#11151d',
      bgSurface: '#1a202c',
      bgSubtle: '#242b38',
      border: '#2d3748',
      ink: '#f1f5f9',
      inkSecondary: '#94a3b8',
      brand: '#fb923c',
      brandStrong: '#ea580c',
      brandSoft: '#2b211a',
    },
    radius: 'soft',
    texture: 'none',
    cardStyle: 'default',
    headingFont: 'plus-jakarta',
    bodyFont: 'inter',
  },
  {
    id: 'light-minimal',
    name: 'Sáng tối giản',
    desc: 'Trắng tinh · Xanh Slate',
    colors: {
      bgPage: '#f8fafc',
      bgSurface: '#ffffff',
      bgSubtle: '#f1f5f9',
      border: '#e2e8f0',
      ink: '#0f172a',
      inkSecondary: '#475569',
      brand: '#334155',
      brandStrong: '#1e293b',
      brandSoft: '#f1f5f9',
    },
    radius: 'soft',
    texture: 'none',
    cardStyle: 'default',
    headingFont: 'plus-jakarta',
    bodyFont: 'inter',
  },
]

export interface ColorPalette {
  id: string
  name: string
  desc: string
  colors: ThemeColors
}

export const COLOR_PALETTES: ColorPalette[] = [
  {
    id: 'pps-orange',
    name: 'Cam PPS',
    desc: 'Kem ấm · Cam',
    colors: BUILTIN_PRESETS[0].colors,
  },
  {
    id: 'notebook-indigo',
    name: 'Chàm sổ tay',
    desc: 'Giấy ấm · Chàm',
    colors: BUILTIN_PRESETS[1].colors,
  },
  {
    id: 'dark-calm',
    name: 'Tối dịu',
    desc: 'Nền tối · Cam dịu',
    colors: BUILTIN_PRESETS[2].colors,
  },
  {
    id: 'slate-minimal',
    name: 'Xanh xám',
    desc: 'Trắng tinh · Xanh xám',
    colors: BUILTIN_PRESETS[3].colors,
  },
  {
    id: 'forest-green',
    name: 'Xanh lá',
    desc: 'Trắng ngà · Xanh rừng',
    colors: {
      bgPage: '#f6fbf7',
      bgSurface: '#ffffff',
      bgSubtle: '#eaf6ee',
      border: '#d3e9da',
      ink: '#16281e',
      inkSecondary: '#4b6356',
      brand: '#15803d',
      brandStrong: '#166534',
      brandSoft: '#e7f8ee',
    },
  },
  {
    id: 'academic-violet',
    name: 'Tím học thuật',
    desc: 'Nền sáng · Tím đậm',
    colors: {
      bgPage: '#faf8ff',
      bgSurface: '#ffffff',
      bgSubtle: '#f3effe',
      border: '#e4dcf8',
      ink: '#1f1b2e',
      inkSecondary: '#58516e',
      brand: '#6d28d9',
      brandStrong: '#5b21b6',
      brandSoft: '#f1ebff',
    },
  },
]

export const DEFAULT_UI_SETTINGS: UiSettings = {
  presetId: 'pps-default',
  colors: { ...BUILTIN_PRESETS[0].colors },
  navbarMode: 'fixed',
  navbarPosition: 'left',
  density: 'normal',
  radius: 'soft',
  maxWidth: 'full',
  texture: 'none',
  cardStyle: 'default',
  headingFont: 'nunito',
  bodyFont: 'nunito',
  fontSize: 16,
  lessonFontSize: 16,
  lineHeight: 1.6,
  reduceMotion: false,
  hideCamInPractice: false,
  soundEnabled: true,
  soundVolume: 80,
  buttonStyle: 'soft-glow',
  buttonEffect: 'sheen',
  buttonColors: {
    bg: '#e8590c',
    text: '#ffffff',
    edge: '#c2410c',
  },
  transitionOrigin: 'click',
  bubblePos: { x: -1, y: -1 },
  savedPresets: [],
}

export const FONT_STACKS: Record<FontChoice, string> = {
  nunito: '"Nunito Variable", "Nunito", system-ui, sans-serif',
  lora: '"Lora", Georgia, serif',
  'plus-jakarta': '"Plus Jakarta Sans", system-ui, sans-serif',
  inter: '"Inter", system-ui, sans-serif',
}

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '').trim()
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean
  const num = Number.parseInt(full, 16)
  if (Number.isNaN(num)) return [0, 0, 0]
  return [(num >> 16) & 255, (num >> 8) & 255, num & 255]
}

function relLuminance([r, g, b]: [number, number, number]): number {
  const toLinear = (c: number) => {
    const s = c / 255
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4
  }
  return 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b)
}

/** Tính tỷ lệ tương phản WCAG giữa màu chữ và màu nền. */
export function getContrastRatio(fgHex: string, bgHex: string): number {
  const l1 = relLuminance(hexToRgb(fgHex))
  const l2 = relLuminance(hexToRgb(bgHex))
  const lighter = Math.max(l1, l2)
  const darker = Math.min(l1, l2)
  return Math.round(((lighter + 0.05) / (darker + 0.05)) * 10) / 10
}
