<script setup lang="ts">
import { useContractConfigStoreHook } from "@/store/modules/contractConfig";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import ImportFill from "@iconify-icons/ri/upload-2-line";
import ExportFill from "@iconify-icons/ri/download-2-line";
import ResetFill from "@iconify-icons/ri/restart-line";
import BatchFill from "@iconify-icons/ri/folders-line";
import TrendCharts from "@iconify-icons/ri/bar-chart-line";
import Money from "@iconify-icons/ri/money-cny-circle-line";
import type { ContractConfig } from "types/contract-config";
import { ElMessageBox } from "element-plus";
import { computed, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { Search } from "@element-plus/icons-vue";
import SmartLayout from "../SmartLayout.vue";
import ConfigEditDrawer from "./components/ConfigEditDrawer.vue";
import BatchOperationDialog from "./components/BatchOperationDialog.vue";
import TradeTimeMatrix from "./components/TradeTimeMatrix.vue";

defineOptions({
  name: "ContractConfig"
});

const { t } = useI18n();
const configStore = useContractConfigStoreHook();
const tradePanelStore = useTradePanelStoreHook();

// 搜索和筛选
const searchKeyword = ref("");
const filterExchange = ref("SHFE");
const filterOnlyCustom = ref(false);

// 分页
const currentPage = ref(1);
const pageSize = ref(20);
const pageSizeOptions = [10, 20, 50, 100];

// 弹窗状态
const editDrawerVisible = ref(false);
const batchDialogVisible = ref(false);
const currentConfig = ref<ContractConfig | null>(null);
const currentBatchType = ref<"leverage" | "commission" | null>(null);
const importFileInput = ref<HTMLInputElement | null>(null);

// 表格多选
const tableRef = ref<any>(null);
const selectedContracts = ref<ContractConfig[]>([]);

// 加载状态
const dataLoading = computed(() => configStore.loading);

// 过滤后的配置列表
const filteredConfigs = computed(() => {
  let result = [...configStore.configList];

  // 关键词筛选
  if (searchKeyword.value) {
    const keyword = searchKeyword.value.toLowerCase();
    result = result.filter(
      c =>
        c.symbol.toLowerCase().includes(keyword) ||
        (c.name && c.name.toLowerCase().includes(keyword)) ||
        c.contractId.toLowerCase().includes(keyword)
    );
  }

  // 交易所筛选
  if (filterExchange.value) {
    result = result.filter(c => c.exchange === filterExchange.value);
  }

  // 仅看自定义
  if (filterOnlyCustom.value) {
    result = result.filter(c => !!c.customConfig);
  }

  return result;
});

// 分页后的数据
const paginatedConfigs = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value;
  const end = start + pageSize.value;
  return filteredConfigs.value.slice(start, end);
});

// 总条数
const totalCount = computed(() => filteredConfigs.value.length);

// 交易所列表
const exchanges = computed(() => {
  const set = new Set(configStore.configList.map(c => c.exchange));
  return [...set];
});

// 选中的可编辑合约（仅 PLAYBACK）
const editableSelectedContracts = computed(() =>
  selectedContracts.value.filter(c => c.channelType === "PLAYBACK")
);

// 是否有选中的可编辑合约
const hasEditableSelection = computed(() => editableSelectedContracts.value.length > 0);

// 初始化加载
onMounted(() => {
  loadData();
});

// 加载数据
const loadData = () => {
  configStore.loadConfigs();
};

// 处理编辑
const handleEdit = (config: ContractConfig) => {
  currentConfig.value = config;
  editDrawerVisible.value = true;
};

// 处理表格多选变化
const handleSelectionChange = (selection: ContractConfig[]) => {
  selectedContracts.value = selection;
};

// 处理批量操作
const handleBatchOperation = (type: "leverage" | "commission") => {
  if (editableSelectedContracts.value.length === 0) {
    return;
  }
  currentBatchType.value = type;
  batchDialogVisible.value = true;
};

// 处理批量重置
const handleBatchReset = () => {
  if (editableSelectedContracts.value.length === 0) {
    return;
  }
  ElMessageBox.confirm(
    t("contractConfig.confirmBatchReset", { count: editableSelectedContracts.value.length }),
    t("message.warning"),
    {
      type: "warning",
      confirmButtonText: t("action.confirm"),
      cancelButtonText: t("action.cancel")
    }
  )
    .then(async () => {
      const promises = editableSelectedContracts.value.map(c =>
        configStore.resetToDefault(c.contractId)
      );
      await Promise.all(promises);
      selectedContracts.value = [];
      tableRef.value?.clearSelection();
    })
    .catch(() => {});
};

// 处理导入
const handleImport = () => {
  importFileInput.value?.click();
};

// 处理文件选择
const handleFileSelected = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (file) {
    configStore.importConfigs(file);
  }
  input.value = "";
};

// 处理导出
const handleExport = () => {
  configStore.exportConfigs();
};

// 处理保存完成
const handleSaved = () => {
  loadData();
};

// 处理批量操作完成
const handleBatchCompleted = () => {
  selectedContracts.value = [];
  tableRef.value?.clearSelection();
  loadData();
};

// 处理分页变化
const handlePageChange = (page: number) => {
  currentPage.value = page;
};

// 处理每页条数变化
const handleSizeChange = (size: number) => {
  pageSize.value = size;
  currentPage.value = 1;
};

// 交易所中英文名称映射
const exchangeNameMap: Record<string, string> = {
  SHFE: "上期所",
  DCE: "大商所",
  CZCE: "郑商所",
  CFFEX: "中金所",
  INE: "上期能源",
  GFEX: "广期所",
  SIM: "模拟交易所",
  // 国内交易所
  SSE: "上交所",
  SZSE: "深交所",
  BSE: "北交所",
  // 港股
  SEHK: "港交所",
  // 国际交易所
  NYSE: "纽交所",
  NASDAQ: "纳斯达克",
  // 加密货币交易所
  BINANCE: "币安",
  OKX: "欧易"
};

// 交易所标签类型
const getExchangeTagType = (exchange: string) => {
  const colorMap: Record<string, any> = {
    SHFE: "primary",
    DCE: "success",
    CZCE: "warning",
    CFFEX: "danger",
    INE: "info",
    GFEX: "",
    SIM: "info",
    // 国内交易所
    SSE: "danger",
    SZSE: "success",
    BSE: "warning",
    // 港股
    HKEX: "primary",
    // 国际交易所
    NYSE: "danger",
    NASDAQ: "success",
    // 加密货币交易所
    BINANCE: "warning",
    OKX: "info"
  };
  return colorMap[exchange] || "";
};

// 格式化保证金率显示
const formatMarginRatio = (config: ContractConfig) => {
  const customRatio = config.customConfig?.marginRatio;
  const defaultRatio = config.defaultMarginRatio;
  const ratio = customRatio ?? defaultRatio;
  if (!ratio || ratio <= 0) return "-";
  const leverageValue = Math.round(1 / ratio);
  return `${(ratio * 100).toFixed(0)}% / ${leverageValue}x`;
};

// 格式化手续费显示
const formatCommission = (config: ContractConfig) => {
  // 优先使用自定义值，否则使用系统默认值
  const type = config.customConfig?.commissionType ?? config.defaultCommissionType;
  const fee = config.customConfig?.commissionFee ?? config.defaultCommissionFee;
  const rate = config.customConfig?.commissionRate ?? config.defaultCommissionRate;

  if (!type) return "-";
  switch (type) {
    case "FIXED":
      return `${(fee ?? 0).toFixed(2)}`;
    case "RATE":
      return `${((rate ?? 0) * 10000).toFixed(1)}‱`;
    default:
      return "-";
  }
};
</script>

<template>
  <SmartLayout>
    <template #header>
      <div class="w-full flex justify-between items-center mb-4">
        <div class="flex items-center gap-2">
          <el-button id="btnImport" :icon="useRenderIcon(ImportFill)" @click="handleImport">
            {{ t("contractConfig.import") }}
          </el-button>
          <el-button id="btnExport" :icon="useRenderIcon(ExportFill)" @click="handleExport">
            {{ t("contractConfig.export") }}
          </el-button>
          <el-divider direction="vertical" />
          <!-- 批量操作按钮组 -->
          <div class="batch-operation-wrapper">
            <transition name="batch-fade" mode="out-in">
              <el-dropdown
                v-if="hasEditableSelection"
                id="btnBatchOperations"
                key="batch-btn"
                split-button
                type="primary"
                :icon="useRenderIcon(BatchFill)"
                class="batch-dropdown"
              >
                {{ t("contractConfig.batchOperations") }} ({{ editableSelectedContracts.length }})
                <template #dropdown>
                  <el-dropdown-menu id="menuBatchOperations">
                    <el-dropdown-item
                      id="btnBatchSetLeverage"
                      @click="handleBatchOperation('leverage')"
                    >
                      <el-icon><component :is="useRenderIcon(TrendCharts)" /></el-icon>
                      {{ t("contractConfig.batchSetLeverage") }}
                    </el-dropdown-item>
                    <el-dropdown-item
                      id="btnBatchSetCommission"
                      @click="handleBatchOperation('commission')"
                    >
                      <el-icon><component :is="useRenderIcon(Money)" /></el-icon>
                      {{ t("contractConfig.batchSetCommission") }}
                    </el-dropdown-item>
                    <el-dropdown-item id="btnBatchReset" divided @click="handleBatchReset">
                      <el-icon><component :is="useRenderIcon(ResetFill)" /></el-icon>
                      <span class="text-danger">{{ t("contractConfig.batchReset") }}</span>
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <el-tag v-else key="batch-hint" type="info" size="default" class="batch-hint-tag">
                {{ t("contractConfig.selectContractsForBatch") }}
              </el-tag>
            </transition>
          </div>
        </div>

        <div class="flex items-center gap-3">
          <el-select
            id="optExchangeFilter"
            v-model="filterExchange"
            data-cy="optExchangeFilter"
            :placeholder="t('contractConfig.allExchanges')"
            clearable
            style="width: 120px"
          >
            <el-option
              v-for="ex in exchanges"
              :key="ex"
              :label="ex"
              :value="ex"
              :title="exchangeNameMap[ex] ? `${ex} - ${exchangeNameMap[ex]}` : ex"
            />
          </el-select>
          <el-input
            id="txtSearchKeyword"
            v-model="searchKeyword"
            :placeholder="t('contractConfig.searchPlaceholder')"
            clearable
            style="width: 220px"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
          <el-checkbox id="chkOnlyCustom" v-model="filterOnlyCustom" data-cy="chkOnlyCustom">
            {{ t("contractConfig.onlyCustom") }}
          </el-checkbox>
        </div>
      </div>
    </template>

    <template #default>
      <el-table
        id="tblContractConfig"
        ref="tableRef"
        v-loading="dataLoading"
        border
        :data="paginatedConfigs"
        row-key="contractId"
        highlight-current-row
        :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px - 34px)`"
        @selection-change="handleSelectionChange"
        @row-click="(_row, _column, _event) => handleEdit(_row)"
      >
        <!-- 多选列 -->
        <el-table-column type="selection" width="55" align="center" />

        <!-- 合约代码 -->
        <el-table-column
          prop="symbol"
          :label="t('contractConfig.symbol')"
          show-overflow-tooltip
          min-width="100"
          align="center"
        >
          <template #default="{ row }">
            {{ row.symbol }}
          </template>
        </el-table-column>

        <!-- 合约名称 -->
        <el-table-column
          prop="name"
          :label="t('contractConfig.name')"
          show-overflow-tooltip
          min-width="140"
          align="center"
        >
          <template #default="{ row }">
            {{ row.name || row.symbol }}
          </template>
        </el-table-column>

        <!-- 交易所 -->
        <el-table-column
          prop="exchange"
          :label="t('contractConfig.exchange')"
          width="120"
          align="center"
        >
          <template #default="{ row }">
            <span
              class="exchange-tag"
              :class="row.exchange ? `ex-${row.exchange.toLowerCase()}` : ''"
            >
              {{ row.exchange }}
            </span>
          </template>
        </el-table-column>

        <!-- 渠道 -->
        <el-table-column
          prop="gatewayId"
          :label="t('contractConfig.gatewayId')"
          width="100"
          align="center"
          show-overflow-tooltip
        />

        <!-- 产品类型 -->
        <el-table-column
          prop="productClass"
          :label="t('contractConfig.productClass')"
          width="120"
          align="center"
        >
          <template #default="{ row }">
            <span class="product-tag">{{
              row.productClass ? t(`productClass.${row.productClass.toLowerCase()}`) : "-"
            }}</span>
          </template>
        </el-table-column>

        <!-- 保证金率 -->
        <el-table-column :label="t('contractConfig.marginRatio')" min-width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'custom-value': !!row.customConfig?.marginRatio }">
              {{ formatMarginRatio(row) }}
            </span>
          </template>
        </el-table-column>

        <!-- 手续费类型 -->
        <el-table-column :label="t('contractConfig.commissionType')" min-width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'custom-value': !!row.customConfig?.commissionType }">
              {{
                (row.customConfig?.commissionType || row.defaultCommissionType) === "FIXED"
                  ? t("contractConfig.fixed")
                  : t("contractConfig.rate")
              }}
            </span>
          </template>
        </el-table-column>

        <!-- 手续费 -->
        <el-table-column :label="t('contractConfig.commission')" min-width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'custom-value': !!row.customConfig?.commissionType }">
              {{ formatCommission(row) }}
            </span>
          </template>
        </el-table-column>

        <!-- 交易时段矩阵 -->
        <el-table-column :label="t('contractConfig.tradeTimeSlots')" min-width="240" align="center">
          <template #default="{ row }">
            <TradeTimeMatrix
              :time-slots="row.defaultTradeTimeSlots || []"
              :is-custom="false"
              size="small"
            />
          </template>
        </el-table-column>

        <!-- 状态 -->
        <el-table-column
          :label="t('contractConfig.status')"
          width="100"
          align="center"
          fixed="right"
        >
          <template #default="{ row }">
            <el-tag v-if="row.channelType !== 'PLAYBACK'" type="warning" size="small">
              {{ t("contractConfig.readonly") }}
            </el-tag>
            <el-tag v-else-if="row.customConfig" type="success" size="small">
              {{ t("contractConfig.custom") }}
            </el-tag>
            <el-tag v-else type="info" size="small">
              {{ t("contractConfig.default") }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <div id="paginationContractConfig" class="pagination-wrapper">
        <el-pagination
          id="pagination"
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :page-sizes="pageSizeOptions"
          :total="totalCount"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </template>

    <template #popups>
      <!-- 编辑抽屉 -->
      <ConfigEditDrawer
        v-model:visible="editDrawerVisible"
        :config="currentConfig"
        @saved="handleSaved"
      />

      <!-- 批量操作对话框 -->
      <BatchOperationDialog
        v-model:visible="batchDialogVisible"
        :type="currentBatchType"
        :contracts="editableSelectedContracts"
        @completed="handleBatchCompleted"
      />

      <!-- 隐藏的文件输入 -->
      <input
        id="fileImport"
        ref="importFileInput"
        type="file"
        accept=".csv"
        style="display: none"
        @change="handleFileSelected"
      />
    </template>
  </SmartLayout>
</template>

<style scoped lang="scss">
.w-full {
  width: 100%;
}

.flex {
  display: flex;
}

.justify-between {
  justify-content: space-between;
}

.items-center {
  align-items: center;
}

.gap-2 {
  gap: 8px;
}

.gap-3 {
  gap: 12px;
}

.custom-value {
  font-weight: 500;
  color: var(--el-color-success);
}

.text-danger {
  color: var(--el-color-danger);
}

/* 交易所标签样式 */
.exchange-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 2px 10px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.5px;
  border-radius: 4px;

  &.ex-shfe {
    color: #1677ff;
    background: rgb(22 119 255 / 10%);
  }

  &.ex-dce {
    color: #52c41a;
    background: rgb(82 196 26 / 10%);
  }

  &.ex-czce {
    color: #fa8c16;
    background: rgb(250 140 22 / 10%);
  }

  &.ex-cffex {
    color: #f5222d;
    background: rgb(245 34 45 / 10%);
  }

  &.ex-ine {
    color: #8c8c8c;
    background: rgb(140 140 140 / 10%);
  }

  &.ex-gfex {
    color: #722ed1;
    background: rgb(114 46 209 / 10%);
  }

  &.ex-sim {
    color: #13c2c2;
    background: rgb(19 194 194 / 10%);
  }

  &.ex-sse {
    color: #f5222d;
    background: rgb(245 34 45 / 10%);
  }

  &.ex-szse {
    color: #52c41a;
    background: rgb(82 196 26 / 10%);
  }

  &.ex-bse {
    color: #fa8c16;
    background: rgb(250 140 22 / 10%);
  }

  &.ex-hkex {
    color: #1677ff;
    background: rgb(22 119 255 / 10%);
  }

  &.ex-nyse {
    color: #f5222d;
    background: rgb(245 34 45 / 10%);
  }

  &.ex-nasdaq {
    color: #52c41a;
    background: rgb(82 196 26 / 10%);
  }

  &.ex-binance {
    color: #f0b90b;
    background: rgb(240 185 11 / 10%);
  }

  &.ex-okx {
    color: #8c8c8c;
    background: rgb(140 140 140 / 10%);
  }
}

/* 渠道标签 */
.gateway-tag {
  display: inline-block;
  max-width: 80px;
  padding: 2px 8px;
  overflow: hidden;
  font-size: 12px;
  color: var(--el-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
  background: var(--el-color-primary-light-9);
  border-radius: 4px;
}

/* 产品类型标签 */
.product-tag {
  display: inline-block;
  padding: 2px 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.pagination-wrapper {
  display: flex;
  justify-content: flex-end;
  padding: 12px 0;
}

:deep(.el-table) {
  --el-table-header-bg-color: #181818 !important;
  --el-table-tr-bg-color: #181818 !important;
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}

:deep(.el-table__row:hover) {
  cursor: pointer;
}

/* 批量操作按钮过渡动画 */
.batch-operation-wrapper {
  display: inline-flex;
  align-items: center;
  min-width: 180px;
  height: 32px;
  vertical-align: middle;
}

/* Vue transition 动画类 */
.batch-fade-enter-active,
.batch-fade-leave-active {
  transition: all 0.25s cubic-bezier(0.4, 0, 0.2, 1);
}

.batch-fade-enter-from {
  opacity: 0;
  transform: translateX(10px);
}

.batch-fade-leave-to {
  opacity: 0;
  transform: translateX(-10px);
}
</style>
