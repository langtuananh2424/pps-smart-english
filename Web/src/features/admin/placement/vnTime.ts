// Ca thi và link đầu vào nhập, hiện theo giờ Việt Nam (UTC+7, không đổi giờ mùa) bất kể múi giờ của máy.
const shift = (d: Date) => new Date(d.getTime() + 7 * 3_600_000).toISOString()

export const vnDate = (iso: string | Date) => shift(new Date(iso)).slice(0, 10) // YYYY-MM-DD
export const vnClock = (iso: string | Date) => shift(new Date(iso)).slice(11, 16)
export const vnDay = (iso: string) => vnDate(iso).split('-').reverse().join('/')
export const vnFull = (iso: string | null | undefined) => (iso ? `${vnDay(iso)} ${vnClock(iso)}` : '—')
export const sessionLabel = (s: { startsAt: string; entryUntil: string }) => `${vnDay(s.startsAt)} ${vnClock(s.startsAt)}–${vnClock(s.entryUntil)}`
// date: YYYY-MM-DD, time: HH:mm; thiếu một phần thì Date không hợp lệ.
export const fromVn = (date: string, time: string) => new Date(`${date}T${time}:00+07:00`)
