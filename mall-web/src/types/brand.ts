/** 仅编译期的字符串品牌，帮助区分金额和游标；运行时仍是 string，不自动验证内容。 */
export type MoneyString = string & { readonly __brand: 'MoneyString' }
export type OpaqueCursor = string & { readonly __brand: 'OpaqueCursor' }
