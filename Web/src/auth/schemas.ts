import { z } from 'zod'

export const emailSchema = z.string().trim().min(1, 'Vui lòng nhập email').email('Email không hợp lệ')

// D-208: email không bắt buộc; bỏ trống thì gửi undefined.
export const optionalEmailSchema = z
  .string()
  .trim()
  .refine((v) => v === '' || z.string().email().safeParse(v).success, 'Email không hợp lệ')
  .transform((v) => (v === '' ? undefined : v.toLowerCase()))

// Cùng luật với backend (Usernames.REGEX): 3–30 ký tự a–z, số, dấu chấm, gạch dưới; bắt đầu bằng chữ hoặc số.
export const USERNAME_RULE = '3–30 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới, bắt đầu bằng chữ hoặc số'
export const usernameSchema = z
  .string()
  .trim()
  .min(1, 'Vui lòng nhập tên đăng nhập')
  .transform((v) => v.toLowerCase())
  .refine((v) => /^[a-z0-9][a-z0-9._]{2,29}$/.test(v), `Tên đăng nhập gồm ${USERNAME_RULE}`)

// Ô đăng nhập nhận tên đăng nhập hoặc email.
export const identifierSchema = z.string().trim().min(1, 'Vui lòng nhập tên đăng nhập hoặc email')

// Backend: tối thiểu 8 ký tự, tối đa 72 byte UTF-8 (giới hạn BCrypt).
export const passwordSchema = z
  .string()
  .min(8, 'Mật khẩu tối thiểu 8 ký tự')
  .refine((p) => new TextEncoder().encode(p).length <= 72, 'Mật khẩu tối đa 72 byte')

// Dùng với .superRefine cho form có `password` + `confirm`.
export const confirmMatches = (v: { password: string; confirm: string }, ctx: z.RefinementCtx) => {
  if (v.password !== v.confirm) ctx.addIssue({ code: 'custom', path: ['confirm'], message: 'Mật khẩu nhập lại không khớp' })
}
