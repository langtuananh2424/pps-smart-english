// Link phòng Nói (D-262): chỉ https, có tên miền, tối đa 500 ký tự, không kèm thông tin đăng nhập. Máy chủ kiểm lại.
export function isRoomUrl(value: string) {
  try {
    const u = new URL(value)
    return value.length <= 500 && u.protocol === 'https:' && u.hostname.includes('.') && !u.username && !u.password
  } catch {
    return false
  }
}
export const ROOM_ERROR = 'Link phải bắt đầu bằng https://'
