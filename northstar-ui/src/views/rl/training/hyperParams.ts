/** 超参数输入框的小数位数上限（避免浮点运算产生的超长小数位噪声） */
export const MAX_FRACTION_DIGITS = 10;

/** 数值实际的小数位数（展开科学计数法后统计） */
export function decimalDigitsOf(value: number): number {
  if (!Number.isFinite(value)) return 0;
  const text = value.toString();
  if (text.includes("e")) {
    const [mantissa = "0", exponent = "0"] = text.split("e");
    const fracDigits = (mantissa.split(".")[1] || "").length;
    return Math.max(0, fracDigits - parseInt(exponent, 10));
  }
  const dotIdx = text.indexOf(".");
  return dotIdx < 0 ? 0 : text.length - dotIdx - 1;
}

/**
 * 超参数输入框精度：
 * - 整数字段固定 0 位小数；
 * - 浮点字段默认 4 位小数，实际小数位超过 4 位时按实际精度显示（封顶 MAX_FRACTION_DIGITS）。
 */
export function hyperPrecisionOf(type: string | undefined, value: number | undefined): number {
  if (type === "INTEGER") return 0;
  return Math.min(MAX_FRACTION_DIGITS, Math.max(4, decimalDigitsOf(value ?? 0)));
}
