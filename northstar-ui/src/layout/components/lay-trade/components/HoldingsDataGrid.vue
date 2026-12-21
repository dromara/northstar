<script setup lang="ts">
import { ElTable } from "element-plus";
import { PositionVO } from "types/northstar";
import { computed } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  data: {
    type: Array<PositionVO>,
    default: () => []
  }
});
const emit = defineEmits(["selected"]);
const { t, locale } = useI18n();

const handleCurrentChange = (val: PositionVO | undefined) => {
  if (val) {
    emit("selected", val);
  }
};

const visiblePosition = computed(() => {
  return props.data.filter((item: PositionVO) => Number(item.total) > 0);
});
</script>
<template>
  <el-table
    :data="visiblePosition"
    style="width: 100%"
    border
    highlight-current-row
    height="100%"
    size="small"
    @current-change="handleCurrentChange"
  >
    <el-table-column
      :prop="`${locale === 'zh' ? 'name' : 'symbol'}`"
      :label="t('tradePanel.table.itemName')"
      min-width="180"
      align="center"
    />
    <el-table-column
      prop="dir"
      :label="t('tradePanel.table.direction')"
      min-width="60"
      align="center"
    >
      <template #default="scope">
        {{
          { PD_Long: t("tradePanel.direction.long"), PD_Short: t("tradePanel.direction.short") }[
            scope.row.dir
          ] || "-"
        }}
      </template>
    </el-table-column>
    <el-table-column
      prop="total"
      :label="t('tradePanel.table.position')"
      min-width="80"
      align="center"
    />
    <el-table-column
      prop="available"
      :label="t('tradePanel.table.availablePosition')"
      min-width="80"
      align="center"
    />
    <el-table-column
      prop="openPrice"
      :label="t('tradePanel.table.avgOpenPrice')"
      min-width="100"
      align="center"
    />
    <el-table-column
      prop="lastPrice"
      :label="t('priceboard.latestPrice')"
      min-width="100"
      align="center"
    />
    <el-table-column
      prop="profit"
      :label="t('tradePanel.table.profit')"
      min-width="100"
      align="center"
    />
  </el-table>
</template>
<style lang="scss" scoped>
.el-table {
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}
</style>
