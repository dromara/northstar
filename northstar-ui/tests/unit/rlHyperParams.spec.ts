import {
  decimalDigitsOf,
  hyperPrecisionOf,
  MAX_FRACTION_DIGITS
} from "@/views/rl/training/hyperParams";
import { describe, expect, it } from "vitest";

describe("decimalDigitsOf", () => {
  it("统计常规小数位数", () => {
    expect(decimalDigitsOf(0)).toBe(0);
    expect(decimalDigitsOf(128)).toBe(0);
    expect(decimalDigitsOf(0.99)).toBe(2);
    expect(decimalDigitsOf(0.005)).toBe(3);
    expect(decimalDigitsOf(0.00005)).toBe(5);
  });

  it("展开科学计数法后统计", () => {
    expect(decimalDigitsOf(5e-4)).toBe(4);
    expect(decimalDigitsOf(1.5e-7)).toBe(8);
    expect(decimalDigitsOf(1e21)).toBe(0);
  });

  it("非有限值按 0 位处理", () => {
    expect(decimalDigitsOf(NaN)).toBe(0);
    expect(decimalDigitsOf(Infinity)).toBe(0);
  });
});

describe("hyperPrecisionOf", () => {
  it("整数字段固定 0 位小数", () => {
    expect(hyperPrecisionOf("INTEGER", 128)).toBe(0);
    expect(hyperPrecisionOf("INTEGER", 128.0)).toBe(0);
  });

  it("浮点字段默认 4 位小数", () => {
    expect(hyperPrecisionOf("NUMBER", 0.99)).toBe(4);
    expect(hyperPrecisionOf("NUMBER", 0.005)).toBe(4);
    expect(hyperPrecisionOf("NUMBER", 0)).toBe(4);
  });

  it("实际精度超过 4 位时按实际精度显示", () => {
    expect(hyperPrecisionOf("NUMBER", 0.00005)).toBe(5);
    expect(hyperPrecisionOf("NUMBER", 0.12345678)).toBe(8);
    expect(hyperPrecisionOf("NUMBER", 5e-4)).toBe(4);
  });

  it("超长小数位封顶，避免浮点噪声", () => {
    expect(hyperPrecisionOf("NUMBER", 0.30000000000000004)).toBe(MAX_FRACTION_DIGITS);
    expect(hyperPrecisionOf(undefined, 1.23456789012345)).toBe(MAX_FRACTION_DIGITS);
  });
});
