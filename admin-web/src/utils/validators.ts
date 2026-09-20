import type { FormInstance, FormItemRule, FormRules } from 'element-plus';

export type ValidatorCallback = (error?: string | Error) => void;

export type ValidatorFunction = (rule: unknown, value: unknown, callback: ValidatorCallback) => void;

export const validators = {
  required(message = '此项为必填项'): FormItemRule {
    return { required: true, message, trigger: 'blur' };
  },

  email(message = '请输入正确的邮箱地址'): FormItemRule {
    return {
      type: 'email',
      message,
      trigger: 'blur'
    };
  },

  phone(message = '请输入正确的手机号码'): FormItemRule {
    return {
      pattern: /^1[3-9]\d{9}$/,
      message,
      trigger: 'blur'
    };
  },

  url(message = '请输入正确的URL地址'): FormItemRule {
    return {
      pattern: /^https?:\/\/.+/,
      message,
      trigger: 'blur'
    };
  },

  number(min: number, max: number, message?: string): FormItemRule {
    return {
      type: 'number',
      min,
      max,
      message: message || `请输入${min}到${max}之间的数字`,
      trigger: 'blur'
    };
  },

  integer(message = '请输入整数'): FormItemRule {
    return {
      type: 'integer',
      message,
      trigger: 'blur'
    };
  },

  minLength(min: number, message?: string): FormItemRule {
    return {
      min,
      message: message || `长度不能少于${min}个字符`,
      trigger: 'blur'
    };
  },

  maxLength(max: number, message?: string): FormItemRule {
    return {
      max,
      message: message || `长度不能超过${max}个字符`,
      trigger: 'blur'
    };
  },

  pattern(regex: RegExp, message?: string): FormItemRule {
    return {
      pattern: regex,
      message,
      trigger: 'blur'
    };
  },

  custom(validator: ValidatorFunction, message?: string): FormItemRule {
    return {
      validator,
      message,
      trigger: 'blur'
    };
  },

  confirmPassword(passwordField: { value: unknown }, message = '两次输入的密码不一致'): ValidatorFunction {
    return (_rule, value, callback) => {
      if (!value) {
        callback();
        return;
      }
      const password = passwordField.value;
      if (value !== password) {
        callback(new Error(message));
      } else {
        callback();
      }
    };
  },

  asyncValidate(validator: (value: unknown) => boolean | Promise<boolean>, message = '验证失败'): ValidatorFunction {
    return async (_rule, value, callback) => {
      try {
        const isValid = await validator(value);
        if (isValid) {
          callback();
        } else {
          callback(new Error(message));
        }
      } catch (error) {
        callback(new Error((error as Error).message || message));
      }
    };
  }
};

export const formRules: FormRules = {
  username: [
    validators.required('请输入用户名'),
    validators.minLength(3, '用户名长度不能少于3个字符'),
    validators.maxLength(20, '用户名长度不能超过20个字符'),
    validators.pattern(/^[a-zA-Z0-9_]+$/, '用户名只能包含字母、数字和下划线')
  ],

  password: [
    validators.required('请输入密码'),
    validators.minLength(6, '密码长度不能少于6个字符'),
    validators.maxLength(20, '密码长度不能超过20个字符')
  ],

  confirmPassword: [
    validators.required('请确认密码'),
    validators.custom((_rule, value, callback) => {
      const password = (document.querySelector('input[type="password"]') as HTMLInputElement | null)?.value;
      if (value !== password) {
        callback(new Error('两次输入的密码不一致'));
      } else {
        callback();
      }
    }, '两次输入的密码不一致')
  ],

  email: [
    validators.required('请输入邮箱'),
    validators.email()
  ],

  phone: [
    validators.required('请输入手机号码'),
    validators.phone()
  ],

  name: [
    validators.required('请输入姓名'),
    validators.minLength(2, '姓名长度不能少于2个字符'),
    validators.maxLength(20, '姓名长度不能超过20个字符')
  ],

  idCard: [
    validators.required('请输入身份证号'),
    validators.pattern(/(^\d{15}$)|(^\d{18}$)|(^\d{17}(\d|X|x)$)/, '请输入正确的身份证号')
  ],

  required: [
    validators.required()
  ]
};

export const validateForm = async (formRef: FormInstance | null | undefined): Promise<boolean> => {
  if (!formRef) {
    console.warn('Form ref is null');
    return false;
  }

  try {
    await formRef.validate();
    return true;
  } catch (error) {
    console.error('Form validation failed:', error);
    return false;
  }
};

export const resetForm = (formRef: FormInstance | null | undefined): void => {
  if (!formRef) {
    console.warn('Form ref is null');
    return;
  }
  formRef.resetFields();
};

export const clearForm = (formRef: FormInstance | null | undefined): void => {
  if (!formRef) {
    console.warn('Form ref is null');
    return;
  }
  formRef.clearValidate();
};

export default {
  validators,
  formRules,
  validateForm,
  resetForm,
  clearForm
};
