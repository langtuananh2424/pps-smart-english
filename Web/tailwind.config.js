import plugin from 'tailwindcss/plugin'

/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      // Điện thoại xoay ngang (FR-EX-05, US-508): rộng nhưng thấp
      screens: { land: { raw: '(orientation: landscape) and (max-height: 500px)' } },
      // Màu, bo góc, đổ bóng theo token Figma (trang Design System)
      colors: {
        page: 'var(--pps-bg-page, #fff8f1)',
        surface: 'var(--pps-bg-surface, #ffffff)',
        subtle: 'var(--pps-bg-subtle, #fff1e6)',
        input: '#fffcf9',
        muted: '#f3eeea',
        brand: {
          DEFAULT: 'var(--pps-brand, #e8590c)',
          strong: 'var(--pps-brand-strong, #c2410c)',
          soft: 'var(--pps-brand-soft, #fff1e6)',
          ink: 'var(--pps-brand-strong, #9a3412)',
        },
        ink: {
          // Tailwind 3 không pha được độ trong suốt vào var() nên bg-ink/50 (nền tối sau popup) không sinh ra CSS; có /NN thì dùng rgb.
          DEFAULT: ({ opacityValue: o }) => (!o || String(o).startsWith('var(') ? 'var(--pps-ink, #1f2433)' : `rgb(31 36 51 / ${o})`),
          secondary: 'var(--pps-ink-secondary, #5b6170)',
          muted: '#6b7280',
        },
        line: {
          DEFAULT: 'var(--pps-border, #efe3d8)',
          input: '#f3d9c4',
          subtle: 'var(--pps-border, #f3e3d5)',
          brand: '#fce0cb',
          dashed: '#ffd8bf',
        },
        reward: { bg: '#fff4d6', fg: '#854d0e', star: '#ffb020' },
        ai: { bg: '#f1ebff', DEFAULT: '#6d28d9', edge: '#4c1d95' },
        success: { bg: '#e7f8ee', DEFAULT: '#16a34a', fg: '#15803d' },
        danger: { bg: '#fee2e2', DEFAULT: '#dc2626', edge: '#b91c1c', fg: '#a61c26' },
      },
      fontFamily: { sans: ['var(--pps-font-body, "Nunito Variable", system-ui, sans-serif)'] },
      borderRadius: {
        sm: 'var(--pps-radius-sm, 12px)',
        md: 'var(--pps-radius-md, 16px)',
        lg: 'var(--pps-radius-lg, 24px)',
        xl: 'var(--pps-radius-xl, 32px)',
      },
      boxShadow: {
        'edge-primary': '0 4px 0 #c2410c',
        'edge-ai': '0 4px 0 #4c1d95',
        'edge-success': '0 4px 0 #15803d',
        'edge-danger': '0 4px 0 #b91c1c',
        'edge-neutral': '0 4px 0 #efe3d8',
        'edge-card': '0 2px 0 #efe3d8',
      },
      // Phần trò chơi hóa (HV-GAME): ngắn, chỉ transform/opacity để giữ 60 khung hình; giảm chuyển động thì tắt (index.css).
      keyframes: {
        'cam-pop': { '0%': { transform: 'scale(0.92)' }, '60%': { transform: 'scale(1.05)' }, '100%': { transform: 'none' } },
        'drawer-in': { '0%': { transform: 'translateX(-100%)' }, '100%': { transform: 'none' } },
        'cam-float': { '0%, 100%': { transform: 'none' }, '50%': { transform: 'translateY(-8px)' } },
        'bar-grow': { '0%': { transform: 'scaleX(0)' }, '100%': { transform: 'none' } },
        'xp-rise': { '0%': { opacity: '0', transform: 'translateY(6px)' }, '100%': { opacity: '1', transform: 'none' } },
      },
      animation: {
        'cam-pop': 'cam-pop 320ms ease-out',
        'cam-float': 'cam-float 3s ease-in-out 400ms infinite',
        'bar-grow': 'bar-grow 700ms cubic-bezier(0.22, 1, 0.36, 1) both',
        'xp-rise': 'xp-rise 360ms ease-out both',
        'drawer-in': 'drawer-in 200ms ease-out',
      },
    },
  },
  plugins: [
    // Screen `land` dạng raw làm Tailwind thôi sinh max-sm/md/lg, nên khai báo lại ở đây
    // (cùng media query và thứ tự như bản gốc: trước min-width, `land:` vẫn đứng cuối).
    plugin(({ addVariant }) => {
      addVariant('max-lg', '@media not all and (min-width: 1024px)')
      addVariant('max-md', '@media not all and (min-width: 768px)')
      addVariant('max-sm', '@media not all and (min-width: 640px)')
    }),
  ],
}
