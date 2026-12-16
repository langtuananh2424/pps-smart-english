import { useState } from 'react'
import { MobileHeader } from '../../components/MobileHeader'
import { settingsStore, useUiSettings } from './settingsStore'
import { runThemeRippleTransition } from './themeTransition'
import {
  BUILTIN_PRESETS,
  COLOR_PALETTES,
  getContrastRatio,
  type ButtonEffect,
  type ButtonStyle,
  type CardStyle,
  type ContentWidth,
  type DensityMode,
  type FontChoice,
  type NavbarMode,
  type NavbarPosition,
  type PaperTexture,
  type RadiusScale,
  type TransitionOrigin,
} from './types'

function PillGroup<T extends string | number>({
  label,
  options,
  value,
  onChange,
}: {
  label: string
  options: { value: T; label: string }[]
  value: T
  onChange: (v: T) => void
}) {
  return (
    <div className="space-y-2">
      <p className="text-xs font-bold text-ink-secondary">{label}</p>
      <div className="flex flex-wrap gap-2">
        {options.map((o) => {
          const active = o.value === value
          return (
            <button
              key={String(o.value)}
              type="button"
              onClick={() => onChange(o.value)}
              aria-pressed={active}
              className={`rounded-sm border px-3.5 py-2 text-xs font-bold transition-all ${
                active
                  ? 'border-brand bg-brand-soft text-brand-strong'
                  : 'border-line bg-page text-ink hover:border-brand/50 hover:bg-subtle'
              }`}
            >
              {o.label}
            </button>
          )
        })}
      </div>
    </div>
  )
}

function ToggleRow({
  label,
  checked,
  onChange,
}: {
  label: string
  checked: boolean
  onChange: (next: boolean) => void
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className="flex w-full items-center justify-between gap-3 rounded-sm border border-line bg-page px-3.5 py-2.5 text-left text-xs font-bold text-ink transition-colors hover:border-brand/40"
    >
      <span>{label}</span>
      <span
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors ${
          checked ? 'bg-brand' : 'bg-line'
        }`}
      >
        <span
          className={`inline-block size-4 rounded-full bg-white shadow transition-transform ${
            checked ? 'translate-x-6' : 'translate-x-1'
          }`}
        />
      </span>
    </button>
  )
}

export function SettingsPage() {
  const ui = useUiSettings()
  const [presetName, setPresetName] = useState('')
  const [showSaveBox, setShowSaveBox] = useState(false)
  const [ioOpen, setIoOpen] = useState(false)
  const [ioText, setIoText] = useState('')
  const [ioMsg, setIoMsg] = useState<string | null>(null)

  const contrast = getContrastRatio(ui.colors.ink, ui.colors.bgSurface)
  const contrastOk = contrast >= 4.5

  const handleSavePreset = () => {
    if (!presetName.trim()) return
    settingsStore.saveCustomPreset(presetName)
    setPresetName('')
    setShowSaveBox(false)
  }

  const handleOpenIo = () => {
    setIoText(settingsStore.exportJson())
    setIoMsg(null)
    setIoOpen((v) => !v)
  }

  const handleImport = () => {
    const ok = settingsStore.importJson(ioText)
    setIoMsg(ok ? 'Đã nhập cấu hình thành công!' : 'Mã JSON không hợp lệ.')
  }

  const handleCopyJson = async () => {
    try {
      await navigator.clipboard.writeText(ioText)
      setIoMsg('Đã sao chép cấu hình vào clipboard.')
    } catch {
      setIoMsg('Không thể tự động sao chép, bạn hãy copy thủ công từ khung bên trên.')
    }
  }

  return (
    <div className="space-y-6 pb-8">
      <div className="md:hidden">
        <MobileHeader title="Cài đặt giao diện" backTo="/" />
      </div>

      <header className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="hidden text-2xl font-extrabold text-ink md:block">Cài đặt giao diện</h1>
          <p className="mt-1 text-sm font-medium text-ink-secondary">
            Tùy chỉnh sâu chủ đề, thanh điều hướng, bố cục, màu sắc &amp; kiểu chữ — lưu cục bộ trên trình duyệt.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setShowSaveBox((v) => !v)}
            className="shadow-edge-primary rounded-sm bg-brand px-4 py-2 text-xs font-bold text-white"
          >
            + Lưu bộ riêng
          </button>
          <button
            type="button"
            onClick={handleOpenIo}
            className="rounded-sm border border-line bg-surface px-3.5 py-2 text-xs font-bold text-ink hover:bg-subtle"
          >
            Xuất / Nhập cấu hình
          </button>
          <button
            type="button"
            onClick={(e) => runThemeRippleTransition(e, () => settingsStore.reset())}
            className="rounded-sm border border-line bg-surface px-3.5 py-2 text-xs font-bold text-ink-secondary hover:bg-subtle hover:text-ink"
          >
            Khôi phục mặc định
          </button>
        </div>
      </header>

      {showSaveBox && (
        <div className="flex flex-wrap items-center gap-2 rounded-md border border-brand/40 bg-brand-soft/60 p-3">
          <input
            type="text"
            value={presetName}
            onChange={(e) => setPresetName(e.target.value)}
            placeholder="Đặt tên bộ giao diện (vd: Đọc đêm, Sổ tay)..."
            className="min-w-[220px] flex-1 rounded-sm border border-line bg-surface px-3 py-2 text-sm text-ink"
          />
          <button
            type="button"
            onClick={handleSavePreset}
            className="rounded-sm bg-brand px-4 py-2 text-xs font-bold text-white"
          >
            Lưu
          </button>
        </div>
      )}

      {ioOpen && (
        <section className="space-y-3 rounded-md border border-line bg-surface p-4 shadow-edge-card">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-extrabold text-ink">Xuất / Nhập cấu hình</h2>
            <button
              type="button"
              onClick={() => setIoOpen(false)}
              className="text-xs font-bold text-ink-secondary hover:text-ink"
            >
              Đóng
            </button>
          </div>
          <textarea
            rows={5}
            value={ioText}
            onChange={(e) => setIoText(e.target.value)}
            aria-label="Mã cấu hình"
            className="w-full rounded-sm border border-line bg-page p-3 font-mono text-xs text-ink"
          />
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleCopyJson}
              className="rounded-sm border border-line bg-page px-3.5 py-2 text-xs font-bold text-ink hover:bg-subtle"
            >
              Sao chép mã
            </button>
            <button
              type="button"
              onClick={handleImport}
              className="rounded-sm bg-brand px-4 py-2 text-xs font-bold text-white"
            >
              Áp dụng cấu hình này
            </button>
            {ioMsg && <span className="text-xs font-bold text-brand-strong">{ioMsg}</span>}
          </div>
        </section>
      )}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
        <div className="space-y-5">
          {/* Giao diện */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <h2 className="text-base font-extrabold text-ink">Giao diện</h2>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              {BUILTIN_PRESETS.map((p) => {
                const active = ui.presetId === p.id
                return (
                  <button
                    key={p.id}
                    type="button"
                    onClick={(e) => runThemeRippleTransition(e, () => settingsStore.applyBuiltinPreset(p.id))}
                    aria-pressed={active}
                    className={`flex flex-col rounded-md border p-3 text-left transition-all ${
                      active
                        ? 'border-2 border-brand bg-brand-soft/40'
                        : 'border-line bg-page hover:border-brand/50'
                    }`}
                  >
                    <div
                      className="mb-2.5 flex h-10 w-full items-center rounded-sm border px-2"
                      style={{ backgroundColor: p.colors.bgPage, borderColor: p.colors.border }}
                    >
                      <span className="h-2.5 w-8 rounded-full" style={{ backgroundColor: p.colors.brand }} />
                    </div>
                    <span className="text-xs font-extrabold text-ink">{p.name}</span>
                    <span className="mt-0.5 text-[11px] font-medium text-ink-secondary">{p.desc}</span>
                  </button>
                )
              })}
            </div>

            {ui.savedPresets.length > 0 && (
              <div className="space-y-2 border-t border-line pt-3">
                <p className="text-xs font-bold text-ink-secondary">Bộ giao diện đã lưu của bạn</p>
                <div className="flex flex-wrap gap-2">
                  {ui.savedPresets.map((sp) => (
                    <div
                      key={sp.id}
                      className="flex items-center gap-1 rounded-sm border border-line bg-page pl-3 pr-1.5 py-1"
                    >
                      <button
                        type="button"
                        onClick={(e) => runThemeRippleTransition(e, () => settingsStore.applySavedPreset(sp.id))}
                        className="text-xs font-bold text-ink hover:text-brand-strong"
                      >
                        ★ {sp.name}
                      </button>
                      <button
                        type="button"
                        aria-label={`Xóa ${sp.name}`}
                        onClick={() => settingsStore.deleteSavedPreset(sp.id)}
                        className="rounded px-1.5 py-0.5 text-xs text-ink-secondary hover:bg-subtle hover:text-danger-fg"
                      >
                        ×
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div className="border-t border-line pt-3">
              <PillGroup<TransitionOrigin>
                label="Hiệu ứng lan màu khi đổi giao diện"
                value={ui.transitionOrigin}
                onChange={(transitionOrigin) => settingsStore.update({ transitionOrigin })}
                options={[
                  { value: 'click', label: 'Lan từ vị trí bấm' },
                  { value: 'corner', label: 'Lan từ góc phải' },
                  { value: 'random', label: 'Lan từ vị trí ngẫu nhiên' },
                  { value: 'none', label: 'Tắt (Đổi tức thì)' },
                ]}
              />
            </div>
          </section>

          {/* Màu sắc */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-extrabold text-ink">Màu sắc</h2>
              <span
                className={`rounded-full px-3 py-1 text-xs font-bold ${
                  contrastOk ? 'bg-success-bg text-success-fg' : 'bg-danger-bg text-danger-fg'
                }`}
              >
                {contrastOk ? `✓ Tương phản tốt (${contrast}:1)` : `⚠ Tương phản thấp (${contrast}:1)`}
              </span>
            </div>

            <div className="space-y-2">
              <p className="text-xs font-bold text-ink-secondary">Bộ màu có sẵn</p>
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
                {COLOR_PALETTES.map((pal) => {
                  const active =
                    ui.colors.bgPage.toLowerCase() === pal.colors.bgPage.toLowerCase() &&
                    ui.colors.brand.toLowerCase() === pal.colors.brand.toLowerCase()
                  return (
                    <button
                      key={pal.id}
                      type="button"
                      onClick={(e) => runThemeRippleTransition(e, () => settingsStore.applyColorPalette(pal.colors))}
                      aria-pressed={active}
                      className={`flex items-center gap-2.5 rounded-sm border p-2.5 text-left transition-all ${
                        active ? 'border-2 border-brand bg-brand-soft/40' : 'border-line bg-page hover:border-brand/50'
                      }`}
                    >
                      <span className="flex shrink-0 items-center -space-x-1">
                        <span
                          className="size-4 rounded-full border border-line"
                          style={{ backgroundColor: pal.colors.bgPage }}
                        />
                        <span
                          className="size-4 rounded-full border border-white/60"
                          style={{ backgroundColor: pal.colors.brand }}
                        />
                      </span>
                      <span className="min-w-0">
                        <span className="block truncate text-xs font-extrabold text-ink">{pal.name}</span>
                        <span className="block truncate text-[11px] font-medium text-ink-secondary">{pal.desc}</span>
                      </span>
                    </button>
                  )
                })}
              </div>
            </div>

            <div className="space-y-2 border-t border-line pt-3">
              <p className="text-xs font-bold text-ink-secondary">Tùy chỉnh từng màu</p>
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                {(
                  [
                    { key: 'bgPage', label: 'Nền ngoài' },
                    { key: 'bgSurface', label: 'Nền thẻ / trang' },
                    { key: 'ink', label: 'Màu chữ' },
                    { key: 'brand', label: 'Màu nhấn' },
                  ] as const
                ).map((item) => (
                  <label
                    key={item.key}
                    className="flex cursor-pointer items-center gap-2.5 rounded-sm border border-line bg-page p-2.5 hover:border-brand/50"
                  >
                    <input
                      type="color"
                      value={ui.colors[item.key]}
                      onChange={(e) => {
                        const val = e.target.value
                        if (item.key === 'brand') {
                          settingsStore.updateColors({ brand: val, brandStrong: val })
                        } else {
                          settingsStore.updateColors({ [item.key]: val })
                        }
                      }}
                      className="size-8 shrink-0 cursor-pointer rounded border-0 bg-transparent p-0"
                    />
                    <span className="min-w-0">
                      <span className="block text-xs font-bold text-ink">{item.label}</span>
                      <span className="block font-mono text-[11px] text-ink-secondary">{ui.colors[item.key]}</span>
                    </span>
                  </label>
                ))}
              </div>
            </div>
          </section>

          {/* Thanh điều hướng */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <h2 className="text-base font-extrabold text-ink">Thanh điều hướng</h2>
            <PillGroup<NavbarMode>
              label="Kiểu hiển thị"
              value={ui.navbarMode}
              onChange={(navbarMode) => settingsStore.update({ navbarMode })}
              options={[
                { value: 'fixed', label: 'Cố định' },
                { value: 'floating', label: 'Thanh nổi' },
                { value: 'compact', label: 'Ghim gọn (Biểu tượng)' },
                { value: 'bubble', label: 'Bong bóng kéo thả' },
                { value: 'bookmark', label: 'Thẻ kẹp sổ' },
              ]}
            />
            <PillGroup<NavbarPosition>
              label="Vị trí trên máy tính"
              value={ui.navbarPosition}
              onChange={(navbarPosition) => settingsStore.update({ navbarPosition })}
              options={[
                { value: 'left', label: 'Bên trái' },
                { value: 'right', label: 'Bên phải' },
                { value: 'top', label: 'Trên cùng' },
              ]}
            />
          </section>

          {/* Bố cục & Bề mặt */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <h2 className="text-base font-extrabold text-ink">Bố cục, độ bo góc &amp; họa tiết bề mặt</h2>
            <div className="grid gap-4 sm:grid-cols-2">
              <PillGroup<DensityMode>
                label="Mật độ hiển thị"
                value={ui.density}
                onChange={(density) => settingsStore.update({ density })}
                options={[
                  { value: 'comfortable', label: 'Thoáng' },
                  { value: 'normal', label: 'Vừa' },
                  { value: 'compact', label: 'Gọn' },
                ]}
              />
              <PillGroup<RadiusScale>
                label="Độ bo góc"
                value={ui.radius}
                onChange={(radius) => settingsStore.update({ radius })}
                options={[
                  { value: 'square', label: 'Vuông (8px)' },
                  { value: 'soft', label: 'Mềm (16px)' },
                  { value: 'pill', label: 'Tròn (24px)' },
                ]}
              />
              <PillGroup<ContentWidth>
                label="Độ rộng vùng học"
                value={ui.maxWidth}
                onChange={(maxWidth) => settingsStore.update({ maxWidth })}
                options={[
                  { value: '1200', label: '1200px' },
                  { value: '1440', label: '1440px' },
                  { value: 'full', label: 'Toàn màn hình' },
                ]}
              />
              <PillGroup<PaperTexture>
                label="Họa tiết giấy nền"
                value={ui.texture}
                onChange={(texture) => settingsStore.update({ texture })}
                options={[
                  { value: 'none', label: 'Trơn' },
                  { value: 'dots', label: 'Chấm bi' },
                  { value: 'lined', label: 'Kẻ ngang' },
                  { value: 'grid', label: 'Ô ly' },
                ]}
              />
              <PillGroup<CardStyle>
                label="Kiểu thẻ nội dung"
                value={ui.cardStyle}
                onChange={(cardStyle) => settingsStore.update({ cardStyle })}
                options={[
                  { value: 'default', label: 'Chuẩn' },
                  { value: 'sticker', label: 'Giấy dán (Băng dính)' },
                ]}
              />
            </div>
          </section>

          {/* Kiểu chữ, đọc bài & tập trung */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <h2 className="text-base font-extrabold text-ink">Kiểu chữ, đọc bài &amp; giảm chuyển động</h2>
            <div className="grid gap-4 sm:grid-cols-2">
              <PillGroup<FontChoice>
                label="Phông tiêu đề"
                value={ui.headingFont}
                onChange={(headingFont) => settingsStore.update({ headingFont })}
                options={[
                  { value: 'nunito', label: 'Nunito' },
                  { value: 'lora', label: 'Lora (Sổ tay)' },
                  { value: 'plus-jakarta', label: 'Plus Jakarta' },
                ]}
              />
              <PillGroup<FontChoice>
                label="Phông nội dung"
                value={ui.bodyFont}
                onChange={(bodyFont) => settingsStore.update({ bodyFont })}
                options={[
                  { value: 'nunito', label: 'Nunito' },
                  { value: 'inter', label: 'Inter' },
                  { value: 'plus-jakarta', label: 'Plus Jakarta' },
                ]}
              />
              <PillGroup<14 | 16 | 18>
                label="Cỡ chữ chung"
                value={ui.fontSize}
                onChange={(fontSize) => settingsStore.update({ fontSize })}
                options={[
                  { value: 14, label: 'Nhỏ (14px)' },
                  { value: 16, label: 'Vừa (16px)' },
                  { value: 18, label: 'Lớn (18px)' },
                ]}
              />
              <PillGroup<1.4 | 1.6 | 1.8>
                label="Giãn dòng"
                value={ui.lineHeight}
                onChange={(lineHeight) => settingsStore.update({ lineHeight })}
                options={[
                  { value: 1.4, label: 'Chặt (1.4)' },
                  { value: 1.6, label: 'Chuẩn (1.6)' },
                  { value: 1.8, label: 'Thoáng (1.8)' },
                ]}
              />
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              <ToggleRow
                label="Giảm chuyển động"
                checked={ui.reduceMotion}
                onChange={(reduceMotion) => settingsStore.update({ reduceMotion })}
              />
              <ToggleRow
                label="Ẩn trợ lý Cam khi làm bài tập"
                checked={ui.hideCamInPractice}
                onChange={(hideCamInPractice) => settingsStore.update({ hideCamInPractice })}
              />
            </div>
          </section>

          {/* Kiểu nút, hiệu ứng & màu nút */}
          <section className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <h2 className="text-base font-extrabold text-ink">Kiểu nút, hiệu ứng &amp; màu nút</h2>
            <PillGroup<ButtonStyle>
              label="Phong cách nút"
              value={ui.buttonStyle}
              onChange={(buttonStyle) => settingsStore.update({ buttonStyle })}
              options={[
                { value: 'tactile-3d', label: 'Nổi 3D hiện đại' },
                { value: 'soft-glow', label: 'Phát sáng nhẹ' },
                { value: 'pill-glass', label: 'Viên thuốc & Kính mờ' },
                { value: 'flat', label: 'Phẳng' },
                { value: 'outline', label: 'Viền nét' },
                { value: 'tint', label: 'Nền nhạt' },
                { value: 'block', label: 'Khối đậm' },
              ]}
            />
            <PillGroup<ButtonEffect>
              label="Hiệu ứng khi rê chuột & bấm"
              value={ui.buttonEffect}
              onChange={(buttonEffect) => settingsStore.update({ buttonEffect })}
              options={[
                { value: 'sheen', label: 'Vệt sáng + Nâng nhẹ' },
                { value: 'lift', label: 'Nâng nhẹ' },
                { value: 'bounce', label: 'Nảy đàn hồi' },
                { value: 'fill', label: 'Tô màu' },
                { value: 'press', label: 'Lún xuống' },
                { value: 'glow', label: 'Tỏa sáng' },
                { value: 'none', label: 'Tối giản (Chỉ đổi màu)' },
              ]}
            />
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              {(
                [
                  { key: 'bg', label: 'Màu nền nút chính' },
                  { key: 'text', label: 'Màu chữ nút chính' },
                  { key: 'edge', label: 'Màu viền / đáy nút' },
                ] as const
              ).map((item) => (
                <label
                  key={item.key}
                  className="flex cursor-pointer items-center gap-2.5 rounded-sm border border-line bg-page p-2.5 hover:border-brand/50"
                >
                  <input
                    type="color"
                    value={ui.buttonColors[item.key]}
                    onChange={(e) => settingsStore.updateButtonColors({ [item.key]: e.target.value })}
                    className="size-8 shrink-0 cursor-pointer rounded border-0 bg-transparent p-0"
                  />
                  <span className="min-w-0">
                    <span className="block text-xs font-bold text-ink">{item.label}</span>
                    <span className="block font-mono text-[11px] text-ink-secondary">
                      {ui.buttonColors[item.key]}
                    </span>
                  </span>
                </label>
              ))}
            </div>
          </section>
        </div>

        {/* Sticky Live Preview */}
        <aside className="lg:sticky lg:top-6 lg:self-start">
          <div className="space-y-4 rounded-lg border border-line bg-surface p-5 shadow-edge-card">
            <div>
              <h2 className="text-sm font-extrabold text-ink">Xem trước trực tiếp</h2>
              <p className="text-xs text-ink-secondary">
                Mọi thay đổi được áp dụng tức thì trên toàn hệ thống.
              </p>
            </div>
            <div className="space-y-3 rounded-md border border-line bg-page p-4">
              <div className="space-y-3 rounded-md border border-line bg-surface p-4 shadow-edge-card">
                <span className="inline-block rounded-full bg-brand-soft px-2.5 py-0.5 text-[11px] font-bold text-brand-strong">
                  Chủ đề 1.1 · Video
                </span>
                <h3 className="text-lg font-extrabold text-ink">Tên và lời chào khi mới gặp</h3>
                <p className="text-sm text-ink-secondary">
                  Nghe đoạn hội thoại mẫu và trả lời 3 câu hỏi thực hành ngay trong màn hình bài giảng.
                </p>
                <div className="h-2 w-full overflow-hidden rounded-full bg-subtle">
                  <div className="h-full w-3/5 rounded-full bg-brand" />
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    className="shadow-edge-primary rounded-sm bg-brand px-4 py-2 text-xs font-bold text-white"
                  >
                    Tiếp tục học →
                  </button>
                  <button
                    type="button"
                    className="shadow-edge-neutral rounded-sm border-2 border-line bg-surface px-4 py-2 text-xs font-bold text-brand-strong"
                  >
                    Xem chi tiết →
                  </button>
                </div>
              </div>
              <div className="space-y-2 rounded-md border border-line bg-surface p-4">
                <p className="text-[11px] font-bold uppercase tracking-wide text-ink-secondary">
                  Mẫu câu hỏi đọc hiểu
                </p>
                <p className="text-sm font-semibold text-ink">
                  “Good morning! My name is Linh. Nice to meet you.”
                </p>
                <div className="rounded-sm border border-brand bg-brand-soft px-3 py-2 text-xs font-bold text-brand-strong">
                  A. Nice to meet you.
                </div>
                <div className="rounded-sm border border-line bg-page px-3 py-2 text-xs font-semibold text-ink">
                  B. See you tomorrow.
                </div>
              </div>
            </div>
          </div>
        </aside>
      </div>
    </div>
  )
}
