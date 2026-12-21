<script setup lang="ts">
import { Delete } from "@element-plus/icons-vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  data: [Array]
});

const emit = defineEmits(["cancel-order"]);

const { t } = useI18n();
const cancelOrder = item => {
  emit("cancel-order", item);
};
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
      min-width="100"
      align="center"
    />
    <el-table-column prop="total" :label="t('tradePanel.table.orderAmount')" align="center" />
    <el-table-column prop="traded" :label="t('tradePanel.table.orderTraded')" align="center" />
    <el-table-column :label="t('tradePanel.table.withdraw')" align="center">
      <template v-slot="scope">
        <el-button size="small" :icon="Delete" text @click="cancelOrder(scope.row)" />
      </template>
    </el-table-column>
  </el-table>
</template>
