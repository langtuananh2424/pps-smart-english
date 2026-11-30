import camChao from '../../assets/cam-chao.png'

export type CamMood = 'idle' | 'happy' | 'celebrate' | 'oops'

// Tạm giữ Cam ở một trạng thái cố định; hoạt ảnh đổi biểu cảm sẽ bổ sung sau.
export function CamMascot(_props: { mood?: CamMood }) {
  return <img src={camChao} alt="" className="size-full object-contain" />
}
