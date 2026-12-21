<script setup lang="ts">
import { LineTraderDTO } from "types/northstar";
import { Delete } from "@element-plus/icons-vue";
import { useI18n } from "vue-i18n";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";

const { t, locale } = useI18n();
const tradePanelStore = useTradePanelStoreHook();

const removeTrader = (trader: LineTraderDTO) => {
  tradePanelStore.removeLineTrader(trader.id);
};

const showDetails = (dto: LineTraderDTO) => {
  if (dto.orderPrice) {
    return `${t("tradePlan.entry")}: ${dto.orderPrice.toFixed(dto.pricePrecision)}，${t("tradePlan.stopLoss")}: ${dto.stopLossPrice.toFixed(dto.pricePrecision)}，${t("tradePlan.takeProfit")}: ${dto.takeProfitPrice.toFixed(dto.pricePrecision)}`;
  } else {
    if (dto.positionDir === "long" && dto.takeProfitPrice) {
      return `${t("tradePlan.takeProfit")}: ${dto.takeProfitPrice.toFixed(dto.pricePrecision)}`;
    }
    if (dto.positionDir === "long" && dto.stopLossPrice) {
      return `${t("tradePlan.stopLoss")}: ${dto.stopLossPrice.toFixed(dto.pricePrecision)}`;
    }
    if (dto.positionDir === "short" && dto.takeProfitPrice) {
      return `${t("tradePlan.takeProfit")}: ${dto.takeProfitPrice.toFixed(dto.pricePrecision)}`;
    }
    if (dto.positionDir === "short" && dto.stopLossPrice) {
      return `${t("tradePlan.stopLoss")}: ${dto.stopLossPrice.toFixed(dto.pricePrecision)}`;
    }
  }
};
</script>
<template>
  <el-table
    :data="tradePanelStore.traderList"
    style="width: 100%"
    border
    height="100%"
    size="small"
  >
    <el-table-column
      prop="contractName"
      :label="t('tradePanel.table.itemName')"
      min-width="120"
      width="140"
      align="center"
    />
    <el-table-column
      prop="positionDir"
      :label="t('tradePanel.table.direction')"
      width="60"
      align="center"
    >
      <template v-slot="scope">
        {{
          locale === "zh"
            ? { long: "多", short: "空" }[scope.row.positionDir]
            : scope.row.positionDir.substring(0, 1).toUpperCase()
        }}
      </template>
    </el-table-column>
    <el-table-column prop="volume" :label="t('tradePanel.volume')" width="60" align="center" />
    <el-table-column prop="state" :label="t('tradePanel.table.state')" width="100" align="center">
      <template v-slot="scope">
        {{
          locale === "zh"
            ? { STANDBY: "就绪", RUNNING: "运行中" }[scope.row.state]
            : scope.row.state
        }}
      </template>
    </el-table-column>
    <el-table-column :label="t('tradePanel.table.details')" min-width="100" align="center">
      <template v-slot="scope">
        {{ showDetails(scope.row) }}
      </template>
    </el-table-column>
    <el-table-column :label="t('action.remove')" width="80" align="center">
      <template v-slot="scope">
        <el-button size="small" :icon="Delete" text @click="removeTrader(scope.row)" />
      </template>
    </el-table-column>
  </el-table>
</template>
