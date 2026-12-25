// Giờ ca thi luôn theo giờ Việt Nam, không theo múi giờ của máy (D-262).
const timeZone = 'Asia/Ho_Chi_Minh'
const day = new Intl.DateTimeFormat('vi-VN', { timeZone, weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric' })
const hour = new Intl.DateTimeFormat('vi-VN', { timeZone, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

export const slotDay = (iso: string) => day.format(new Date(iso))
export const slotHour = (iso: string) => hour.format(new Date(iso))
