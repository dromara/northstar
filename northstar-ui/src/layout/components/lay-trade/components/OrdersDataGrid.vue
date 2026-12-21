<script setup lang="ts">
import { OrderVO } from "types/northstar";
import { useI18n } from "vue-i18n";

const props = defineProps({
  data: {
    type: Array<OrderVO>,
    default: () => []
  }
});

const { t } = useI18n();
</script>
<template>
  <el-table :data="props.data" style="width: 100%" border height="100%" size="small">
    <el-table-column
      prop="name"
      :label="t('tradePanel.table.itemName')"
      min-width="120"
      align="center"
    />
    <el-table-column
      prop="status"
      :label="t('tradePanel.table.state')"
      min-width="100"
      align="center"
    />
    <el-table-column
      prop="action"
      :label="t('tradePanel.table.action')"
      min-width="80"
      align="center"
    />
    <el-table-column
      prop="price"
      :label="t('tradePanel.table.actionPrice')"
      min-width="100"
      align="center"
    />
    <el-table-column
      prop="total"
      :label="t('tradePanel.table.orderAmount')"
      min-width="80"
      align="center"
    />
    <el-table-column
      prop="traded"
      :label="t('tradePanel.table.orderTraded')"
      align="center"
      min-width="80"
    />
    <el-table-column
      prop="cancelled"
      :label="t('tradePanel.table.orderWithdrawed')"
      align="center"
      width="80"
    />
    <el-table-column
      prop="actionTime"
      :label="t('tradePanel.table.actionTime')"
      min-width="110"
      align="center"
    />
  </el-table>
</template>
