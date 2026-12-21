// 合约配置类型定义

/** 手续费类型 */
export type CommissionType = "FIXED" | "RATE";

/** 交易时段
 * 支持多种格式：
 * - 字符串格式: "09:00"
 * - 数组格式: [9, 0] (小时, 分钟)
 */
export interface TimeSlot {
  start: string | number[];
  end: string | number[];
}

/** 合约配置VO（前端展示使用，包含系统默认值和自定义配置） */
export interface ContractConfig {
  contractId: string;
  unifiedSymbol: string;
  gatewayId?: string;
  channelType?: string;
  symbol: string;
  exchange: string;
  productClass: string;
  name?: string;
  pricePrecision?: number;
  quantityPrecision?: number;
  // 系统默认杠杆配置
  defaultMarginRatio?: number;
  defaultLeverage?: number;

  // 系统默认手续费配置
  defaultCommissionType?: CommissionType;
  defaultCommissionFee?: number;
  defaultCommissionRate?: number;

  // 交易时间配置（系统默认，只读）
  defaultTradeTimeSlots?: TimeSlot[];
  defaultWeekendClosure?: boolean;

  // 自定义配置（null 表示使用系统默认）
  customConfig?: ContractConfigDTO;
}

/** 合约配置DTO（前后端交互使用，保存时提交） */
export interface ContractConfigDTO {
  id?: string;
  contractId: string;

  // 杠杆配置（null 表示不自定义）
  marginRatio?: number;
  leverage?: number;

  // 手续费配置（null 表示不自定义）
  commissionType?: CommissionType;
  commissionFee?: number;
  commissionRate?: number;
}

/** 批量操作结果 */
export interface BatchResult {
  success: number;
  failed: number;
  errors: string[];
}

/** 合约基础信息 */
export interface ContractBaseInfo {
  contractId: string;
  unifiedSymbol: string;
  symbol: string;
  name: string;
  exchange: string;
  productClass: string;
  gatewayId?: string;
}

/** 查询参数 */
export interface ConfigQueryParams {
  keyword?: string;
  exchange?: string;
  productClass?: string;
  gatewayId?: string;
  onlyCustom?: boolean;
}
