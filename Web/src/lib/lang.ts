// Ngôn ngữ người dùng chọn; nguồn duy nhất cho Accept-Language (và giao diện khi được dịch).
export type Lang = 'vi' | 'en'

const KEY = 'pps.lang'
let chosen: Lang | null = null // vẫn đổi được khi trình duyệt chặn localStorage

export function getLang(): Lang {
  if (chosen) return chosen
  try {
    return localStorage.getItem(KEY) === 'en' ? 'en' : 'vi'
  } catch {
    return 'vi'
  }
}

export function setLang(lang: Lang) {
  chosen = lang
  try {
    localStorage.setItem(KEY, lang)
  } catch {
    /* chỉ giữ trong phiên */
  }
}
