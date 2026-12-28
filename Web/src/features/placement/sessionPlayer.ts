// Một thẻ audio dùng chung cho mọi Part của ca thi: iPhone chỉ cho tự phát trên thẻ đã từng phát lúc người dùng bấm.
let player: HTMLAudioElement | null = null
export const sessionPlayer = () => (player ??= new Audio())

// WAV rỗng, đủ để trình duyệt mở quyền phát.
const SILENCE = 'data:audio/wav;base64,UklGRiYAAABXQVZFZm10IBAAAAABAAEAQB8AAEAfAAABAAgAZGF0YQIAAACAgA=='

// Gọi ngay trong lúc bấm "Bắt đầu", trước mọi lệnh chờ.
export function unlockPlayer() {
  const a = sessionPlayer()
  a.src = SILENCE
  void a.play()?.catch(() => {}) // bị chặn thì vào phần Nghe bấm phát
}
