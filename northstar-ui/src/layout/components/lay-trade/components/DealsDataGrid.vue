<script setup lang="ts">
import { useI18n } from "vue-i18n";

const props = defineProps({
  data: [Array]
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
      prop="action"
      :label="t('tradePanel.table.action')"
      min-width="80"
      align="center"
    />
    <el-table-column
      prop="price"
      :label="t('tradePanel.table.actionPrice')"
      min-width="120"
      align="center"
    />
    <el-table-column
      prop="traded"
      :label="t('tradePanel.table.actionVol')"
      min-width="120"
      align="center"
    />
    <el-table-column
      prop="actionTime"
      :label="t('tradePanel.table.actionTime')"
      min-width="120"
      align="center"
    />
  </el-table>
</template>
