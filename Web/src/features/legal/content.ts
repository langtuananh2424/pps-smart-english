// Nội dung hai bộ điều khoản do pháp chế soạn (D-114, D-129, BQ-17). Chưa có bản chính thức thì để sections rỗng:
// trang hiện thông báo "đang hoàn thiện", không tự viết nội dung pháp lý.
// version phải khớp ConsentPolicy của backend (ADULT_TERMS, MINOR_TERMS) vì đó là phiên bản được lưu khi chấp thuận.
export interface LegalSection {
  heading: string
  paragraphs: string[]
}
export interface LegalDoc {
  title: string
  audience: string
  version: string
  effectiveDate: string | null // YYYY-MM-DD
  sections: LegalSection[]
}

export const TERMS: Record<'adult' | 'minor', LegalDoc> = {
  adult: { title: 'Điều khoản sử dụng', audience: 'Người học từ 18 tuổi', version: 'adult-1', effectiveDate: null, sections: [] },
  minor: {
    title: 'Điều khoản dành cho người dưới 18 tuổi',
    audience: 'Người học dưới 18 tuổi và phụ huynh',
    version: 'minor-1',
    effectiveDate: null,
    sections: [],
  },
}
