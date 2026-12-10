// Lớp Tailwind dùng chung cho màn làm bài (token Figma 10.01, 10.36, 415:*).

export const answerResult = 'group-data-[check-result=correct]/question:border-success group-data-[check-result=correct]/question:bg-success-bg group-data-[check-result=correct]/question:opacity-100 group-data-[check-result=incorrect]/question:border-danger group-data-[check-result=incorrect]/question:bg-danger-bg group-data-[check-result=incorrect]/question:opacity-100'
export const answerResultRing = `${answerResult} group-data-[check-result=correct]/question:ring-1 group-data-[check-result=correct]/question:ring-inset group-data-[check-result=correct]/question:ring-success group-data-[check-result=incorrect]/question:ring-1 group-data-[check-result=incorrect]/question:ring-inset group-data-[check-result=incorrect]/question:ring-danger`

// Dòng lựa chọn (trắc nghiệm, chọn từ sai): cao 52, viền 1.5, mã chữ trong ô 32.
export const option = (active: boolean) =>
  `flex min-h-[52px] w-full items-center gap-2.5 rounded-md border-[1.5px] py-2 pl-2 pr-5 text-left text-base font-semibold text-ink answer-hover motion-safe:transition-[transform,colors,box-shadow] motion-safe:active:scale-[0.985] disabled:opacity-60 ${
    active ? `border-brand bg-subtle ${answerResult}` : 'border-line bg-surface hover:border-line-brand hover:bg-page'
  }`
// D-196: ảnh trong lựa chọn cùng khung 4:3, cắt vừa khung (cover); cỡ và vị trí lấy từ data-size, data-pos (mặc định Vừa, giữa).
export const choiceHtml =
  'min-w-0 flex-1 break-words [&_img]:aspect-[4/3] [&_img]:h-auto [&_img]:w-1/2 [&_img]:max-w-full [&_img]:rounded-md [&_img]:object-cover ' +
  '[&_img[data-size=SM]]:w-1/3 [&_img[data-size=LG]]:w-3/4 ' +
  '[&_img[data-pos=top]]:object-top [&_img[data-pos=bottom]]:object-bottom [&_img[data-pos=left]]:object-left [&_img[data-pos=right]]:object-right'
export const optionCode = 'grid size-8 shrink-0 place-items-center rounded-sm bg-subtle text-[13px] font-extrabold text-ink-secondary'

// Ô nhập: cao 52, nền input, viền input.
export const field =
  'min-h-[52px] w-full rounded-md border-[1.5px] border-line-input bg-input px-4 py-3 text-base font-semibold text-ink outline-none placeholder:text-ink-muted focus:border-brand disabled:opacity-60'
export const fieldLabel = 'text-[13px] font-extrabold leading-[18px] text-ink-secondary'

// Chip từ trong câu (nhận diện cấu trúc / chọn từ): nền muted, chọn thì nền brand-soft.
export const token = (active: boolean) =>
  `min-h-11 rounded-[8px] px-3 text-[15px] font-bold text-ink answer-hover motion-safe:transition-[transform,colors,box-shadow] motion-safe:active:scale-[0.97] disabled:opacity-60 ${active ? 'bg-brand-soft' : 'bg-muted hover:bg-subtle'}`

// Thẻ con trong màn nhận diện / xếp khối.
export const panel = 'flex flex-col gap-3 rounded-[22px] border border-line-brand bg-surface p-4'
export const panelTitle = 'text-lg font-black text-ink'

// Nút pill của thanh dưới, hộp thoại và màn kết quả. Lớp shadow-edge-* nhận kiểu nút, màu nút và hiệu ứng rê chuột từ Cài đặt (index.css).
const pill = 'inline-flex h-11 items-center justify-center gap-2 rounded-full px-5 text-base font-black transition-[transform,box-shadow,filter,background-color,color] duration-150 md:px-6'
export const pillNeutral = `${pill} border-[1.5px] border-line-input bg-surface text-ink shadow-edge-neutral disabled:opacity-45`
// Nút chữ: hành động phụ (Bỏ qua) không được nổi hơn nút chính
export const pillGhost = 'inline-flex h-11 items-center justify-center rounded-full px-4 text-base font-extrabold text-ink-secondary underline-offset-4 hover:text-brand-strong hover:underline disabled:opacity-45'
export const pillPrimary = `${pill} bg-brand text-white shadow-edge-primary disabled:cursor-not-allowed disabled:bg-muted disabled:text-ink-muted disabled:shadow-none`
