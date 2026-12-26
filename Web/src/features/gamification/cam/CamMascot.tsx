import { createContext, useContext, type ComponentType } from 'react'
import { CAM_IMAGES, CAM_MOOD_LABELS, type CamMood } from './moods'

export type { CamMood }

export interface CamRenderProps {
  mood: CamMood
  label?: string // có thì Cam mang nghĩa (role img); không thì chỉ trang trí
  className?: string
}

// Strategy: cách vẽ Cam thay được ở một chỗ. Hôm nay là ảnh tĩnh; sau này bọc app bằng
// <CamRendererProvider value={RiveCam}> để dùng tệp .riv mà không sửa màn nào (xem CAM_RIVE_MOOD).
export type CamRenderer = ComponentType<CamRenderProps>

export function StaticCam({ mood, label, className = 'size-full object-contain' }: CamRenderProps) {
  return (
    // key: đổi trạng thái thì phần tử mới chạy hiệu ứng nảy; giảm chuyển động thì CSS tắt hiệu ứng (index.css, motion-safe).
    <img
      key={mood}
      src={CAM_IMAGES[mood]}
      alt={label ?? ''}
      data-mood={mood}
      draggable={false}
      decoding="async"
      className={`${className} select-none motion-safe:animate-cam-pop`}
    />
  )
}

const CamRendererContext = createContext<CamRenderer>(StaticCam)
export const CamRendererProvider = CamRendererContext.Provider

export function CamMascot({ mood = 'idle', labelled = false, className }: { mood?: CamMood; labelled?: boolean; className?: string }) {
  const Renderer = useContext(CamRendererContext)
  return <Renderer mood={mood} label={labelled ? CAM_MOOD_LABELS[mood] : undefined} className={className} />
}
