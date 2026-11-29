import { ApiRequestError } from './session';

const fields = ['displayName', 'email', 'phone', 'password'] as const;
type ApiRegistrationField = (typeof fields)[number];
export type RegistrationField = ApiRegistrationField | 'confirmPassword';
export type RegistrationErrors = Partial<Record<RegistrationField, string>>;

const messages: Record<ApiRegistrationField, Partial<Record<string, string>>> = {
  displayName: {
    NotBlank: 'Nhập họ và tên.',
    Size: 'Họ và tên tối đa 100 ký tự.',
  },
  email: {
    NotBlank: 'Nhập địa chỉ email.',
    Email: 'Email không đúng định dạng. Ví dụ an@example.com.',
    Size: 'Email tối đa 254 ký tự.',
  },
  phone: {
    NotBlank: 'Nhập số điện thoại.',
    Pattern: 'Số điện thoại không đúng định dạng. Ví dụ 0912345678 hoặc +84912345678.',
    Size: 'Số điện thoại tối đa 32 ký tự.',
  },
  password: {
    NotBlank: 'Nhập mật khẩu.',
    Size: 'Mật khẩu cần từ 8 đến 128 ký tự.',
  },
};

export function registrationErrorsFromApi(error: unknown): RegistrationErrors {
  if (!(error instanceof ApiRequestError)) return {};
  if (error.code === 'EMAIL_ALREADY_REGISTERED') return { email: error.message };
  if (error.code === 'PHONE_ALREADY_REGISTERED') return { phone: error.message };

  const errors: RegistrationErrors = {};
  for (const detail of error.details) {
    const field = fields.find((candidate) => candidate === detail.field);
    if (!field) continue;
    const translations = messages[field];
    errors[field] ??= Object.hasOwn(translations, detail.code)
      ? translations[detail.code]
      : detail.message;
  }
  return errors;
}
