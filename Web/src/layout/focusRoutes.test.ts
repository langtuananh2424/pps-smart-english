import { isFocusRoute } from './quickSettings'

// D-190: chế độ tập trung chỉ ở màn làm bài; không áp cho bài giảng, trang kết quả, trang danh sách/giới thiệu lớp.
describe('isFocusRoute (bổ sung)', () => {
  test.each([
    '/the-tu/5/luyen', '/bai-tap/7', '/bai-tap/luyen-them/4', '/ielts/7', '/viet/3', '/noi/3', '/lop/1/bai-giao/2/lam-bai/3',
  ])('%s là màn làm bài', (p) => expect(isFocusRoute(p)).toBe(true))

  test.each([
    '/bai-giang', '/bai-giang/12', '/bai-giang/khoa/3', '/bai-giang/khoa/3/unit/5',
    '/bai-tap/7/ket-qua/9', '/bai-tap/khoa/3/kiem-tra/9/ket-qua', '/bai-tap/khoa/3/kiem-tra',
    '/bai-tap/khoa/3/luyen-tap', '/bai-tap/khoa/3/luyen-them', '/lop/1/bai-giao/2', '/ielts', '/viet', '/noi',
  ])('%s không phải màn làm bài', (p) => expect(isFocusRoute(p)).toBe(false))
})
