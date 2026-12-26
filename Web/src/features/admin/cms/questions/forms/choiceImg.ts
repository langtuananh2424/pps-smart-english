// D-196: ảnh của lựa chọn nằm trong contentHtml dưới dạng <img data-asset-id alt data-size data-pos>, tách riêng khỏi phần chữ.
export const SIZES = [
  ['SM', 'Nhỏ'],
  ['MD', 'Vừa'],
  ['LG', 'Lớn'],
] as const
export const POSITIONS = [
  ['center', 'Giữa'],
  ['top', 'Trên'],
  ['bottom', 'Dưới'],
  ['left', 'Trái'],
  ['right', 'Phải'],
] as const

export interface ChoiceImg {
  assetId: string
  src: string
  alt: string
  size: string
  pos: string
}

export function splitChoiceHtml(html: string): { text: string; img: ChoiceImg | null } {
  const body = new DOMParser().parseFromString(html, 'text/html').body
  const el = body.querySelector('img[data-asset-id]')
  if (!el) return { text: html, img: null }
  const img = {
    assetId: el.getAttribute('data-asset-id') ?? '',
    src: el.getAttribute('src') ?? '',
    alt: el.getAttribute('alt') ?? '',
    size: el.getAttribute('data-size') ?? 'MD',
    pos: el.getAttribute('data-pos') ?? 'center',
  }
  el.remove()
  return { text: body.innerHTML, img }
}

export function joinChoiceHtml(text: string, img: ChoiceImg | null): string {
  if (!img) return text
  const el = document.createElement('img')
  if (img.src) el.setAttribute('src', img.src)
  el.setAttribute('data-asset-id', img.assetId)
  el.setAttribute('alt', img.alt)
  el.setAttribute('data-size', img.size)
  el.setAttribute('data-pos', img.pos)
  return el.outerHTML + text
}
