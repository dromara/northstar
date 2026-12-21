import contractConfigApi from "@/api/contractConfig";
import { message } from "@/utils/message";
import { notify } from "@/utils/notify";
import { defineStore } from "pinia";
import type { BatchResult, ContractConfig, ContractConfigDTO } from "types/contract-config";
import { computed, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { store } from "@/store";

export const useContractConfigStore = defineStore("contractConfigStore", () => {
  const { t } = useI18n();

  // 状态
  const configMap = reactive(new Map<string, ContractConfig>());
  const loading = ref(false);
  const currentConfig = ref<ContractConfig | null>(null);

  // 计算属性
  const configList = computed(() => {
    return [...configMap.values()].sort((a, b) => {
      // 先按交易所排序，再按合约代码排序
      if (a.exchange !== b.exchange) {
        return a.exchange.localeCompare(b.exchange);
      }
      return a.symbol.localeCompare(b.symbol);
    });
  });

  const customConfigList = computed(() => {
    return configList.value.filter(c => !!c.customConfig);
  });

  // 加载所有配置
  const loadConfigs = async (params?: { exchange?: string; onlyCustom?: boolean }) => {
    loading.value = true;
    try {
      let result: ContractConfig[];
      result = await contractConfigApi.findAll(params);

      configMap.clear();
      result.forEach(item => {
        configMap.set(item.contractId, item);
      });
      return result;
    } catch (error) {
      message(t("message.loadFailed"), { type: "error" });
      throw error;
    } finally {
      loading.value = false;
    }
  };

  // 保存配置
  const saveConfig = async (data: ContractConfigDTO) => {
    try {
      const result = await contractConfigApi.save(data);
      configMap.set(result.contractId, result);
      message(t("message.saveSuccess"), { type: "success" });
      notify.warning(t("contractConfig.restartRequired"));
      return result;
    } catch (error) {
      message(t("message.saveFailed"), { type: "error" });
      throw error;
    }
  };

  // 批量保存
  const saveBatch = async (data: ContractConfigDTO[], options?: { silent?: boolean }) => {
    try {
      const result = await contractConfigApi.saveBatch(data);
      if (!options?.silent) {
        if (result.failed > 0) {
          message(
            t("message.batchPartialSuccess", { success: result.success, failed: result.failed }),
            {
              type: "warning"
            }
          );
        } else {
          message(t("message.batchSuccess", { count: result.success }), { type: "success" });
        }
        notify.warning(t("contractConfig.restartRequired"));
        // 刷新列表
        await loadConfigs();
      }
      return result;
    } catch (error) {
      if (!options?.silent) {
        message(t("message.saveFailed"), { type: "error" });
      }
      throw error;
    }
  };

  // 重置为默认
  const resetToDefault = async (contractId: string) => {
    try {
      await contractConfigApi.resetToDefault(contractId);
      configMap.delete(contractId);
      message(t("message.resetSuccess"), { type: "success" });
    } catch (error) {
      message(t("message.resetFailed"), { type: "error" });
      throw error;
    }
  };

  // ========== 前端实现的导入导出功能 ==========

  /**
   * 导出配置为CSV格式
   * 仅导出自定义配置
   */
  const exportConfigs = () => {
    try {
      // 只导出自定义配置
      const customConfigs = customConfigList.value;

      if (customConfigs.length === 0) {
        message(t("contractConfig.noCustomConfigToExport"), { type: "warning" });
        return;
      }

      // 构建 CSV 内容
      const headers = [
        "合约ID",
        "合约代码",
        "交易所",
        "产品类型",
        "网关ID",
        "合约名称",
        "保证金率",
        "杠杆倍数",
        "手续费类型",
        "固定手续费",
        "手续费率"
      ];

      let csv = "\uFEFF"; // BOM for UTF-8
      csv += headers.join(",") + "\n";

      for (const config of customConfigs) {
        const custom = config.customConfig;
        const row = [
          config.contractId,
          config.symbol,
          config.exchange,
          config.productClass,
          config.gatewayId || "",
          config.name || "",
          custom?.marginRatio ?? "",
          custom?.leverage ?? "",
          custom?.commissionType || "",
          custom?.commissionFee ?? "",
          custom?.commissionRate ?? ""
        ];
        csv += row.map(escapeCsvField).join(",") + "\n";
      }

      // 创建下载链接
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `contract-config-${new Date().toISOString().split("T")[0]}.csv`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(url);

      message(t("message.exportSuccess", { count: customConfigs.length }), { type: "success" });
    } catch (error) {
      message(t("message.exportFailed"), { type: "error" });
      throw error;
    }
  };

  /**
   * 从CSV文件导入配置
   * 导入操作本质上是批量保存操作
   */
  const importConfigs = async (file: File): Promise<BatchResult> => {
    try {
      const content = await readFileAsText(file);
      // 统一处理换行符，支持 Windows(\r\n) 和 Unix(\n)
      const lines = content
        .replace(/\r\n/g, "\n")
        .split("\n")
        .filter(line => line.trim());

      if (lines.length < 2) {
        message(t("contractConfig.emptyFile"), { type: "warning" });
        return { success: 0, failed: 0, errors: ["文件为空"] };
      }

      // 解析表头
      const headers = parseCsvLine(lines[0]);

      const dtos: ContractConfigDTO[] = [];
      const parseErrors: string[] = [];

      for (let i = 1; i < lines.length; i++) {
        const line = lines[i].trim();
        if (!line) continue;

        try {
          const fields = parseCsvLine(line);
          const dto = parseCsvRowToDto(headers, fields);
          if (dto) {
            dtos.push(dto);
          }
        } catch (e: any) {
          parseErrors.push(`第${i + 1}行: ${e.message || e}`);
        }
      }

      if (dtos.length === 0) {
        message(t("contractConfig.noValidData"), { type: "warning" });
        return { success: 0, failed: parseErrors.length, errors: parseErrors };
      }

      // 批量保存（使用 silent 模式避免重复消息）
      const result = await saveBatch(dtos, { silent: true });

      // 合并解析错误
      const allErrors = [...parseErrors, ...(result.errors || [])];

      // 显示导入结果
      const totalFailed = parseErrors.length + result.failed;
      if (totalFailed > 0) {
        message(
          t("contractConfig.importResult", {
            success: result.success,
            failed: totalFailed
          }),
          { type: "warning" }
        );
      } else {
        message(t("contractConfig.importSuccess", { count: result.success }), { type: "success" });
      }
      notify.warning(t("contractConfig.restartRequired"));

      // 刷新列表
      await loadConfigs();

      return {
        success: result.success,
        failed: totalFailed,
        errors: allErrors
      };
    } catch (error) {
      message(t("message.importFailed"), { type: "error" });
      throw error;
    }
  };

  // ========== 辅助函数 ==========

  /**
   * 读取文件内容为文本
   */
  const readFileAsText = (file: File): Promise<string> => {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = e => resolve(e.target?.result as string);
      reader.onerror = e => reject(e);
      reader.readAsText(file);
    });
  };

  /**
   * 转义CSV字段
   */
  const escapeCsvField = (field: string | number | boolean | undefined): string => {
    const str = String(field ?? "");
    if (str.includes(",") || str.includes('"') || str.includes("\n")) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  };

  /**
   * 解析CSV行
   */
  const parseCsvLine = (line: string): string[] => {
    const result: string[] = [];
    let current = "";
    let inQuotes = false;

    for (let i = 0; i < line.length; i++) {
      const char = line[i];
      const nextChar = line[i + 1];

      if (char === '"') {
        if (inQuotes && nextChar === '"') {
          current += '"';
          i++; // 跳过下一个引号
        } else {
          inQuotes = !inQuotes;
        }
      } else if (char === "," && !inQuotes) {
        result.push(current.trim());
        current = "";
      } else {
        current += char;
      }
    }

    result.push(current.trim());
    return result;
  };

  /**
   * 解析CSV行为DTO
   */
  const parseCsvRowToDto = (headers: string[], fields: string[]): ContractConfigDTO | null => {
    const getField = (name: string): string => {
      const index = headers.indexOf(name);
      return index >= 0 && index < fields.length ? fields[index] : "";
    };

    // 必须使用合约ID字段
    const contractId = getField("合约ID");
    if (!contractId) {
      throw new Error(t("contractConfig.missingContractId"));
    }

    const dto: ContractConfigDTO = {
      contractId
    };

    // 解析杠杆配置
    const marginRatio = parseFloat(getField("保证金率"));
    if (!isNaN(marginRatio) && marginRatio > 0) {
      dto.marginRatio = marginRatio;
      const leverage = parseInt(getField("杠杆倍数"));
      if (!isNaN(leverage) && leverage > 0) {
        dto.leverage = leverage;
      }
    }

    // 解析手续费配置
    const commissionType = getField("手续费类型") as "FIXED" | "RATE" | "";
    if (commissionType) {
      dto.commissionType = commissionType;

      const commissionFee = parseFloat(getField("固定手续费"));
      if (!isNaN(commissionFee)) {
        dto.commissionFee = commissionFee;
      }

      const commissionRate = parseFloat(getField("手续费率"));
      if (!isNaN(commissionRate)) {
        dto.commissionRate = commissionRate;
      }
    }

    return dto;
  };

  return {
    configList,
    customConfigList,
    loading,
    currentConfig,
    loadConfigs,
    saveConfig,
    saveBatch,
    resetToDefault,
    exportConfigs,
    importConfigs
  };
});

export function useContractConfigStoreHook() {
  return useContractConfigStore(store);
}
