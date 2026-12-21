<script setup lang="ts">
import metadataApi from "@/api/metadata";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { deviceDetection } from "@pureadmin/utils";
import moment from "moment";
import { ContractSimpleInfo } from "types/northstar";
import { computed, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";

defineOptions({
  name: "OptionsCalendar"
});

const isMobile = deviceDetection();
const metadataStore = useMetadataStoreHook();
const tradePanelStore = useTradePanelStoreHook();
const { t } = useI18n();
const channel = ref("");
const selectedMonth = ref<Date>(new Date());
const optionContracts = ref<ContractSimpleInfo[]>([]);

watch(
  () => channel.value,
  () => {
    metadataApi.contracts(channel.value, "期权链").then((items: ContractSimpleInfo[]) => {
      optionContracts.value = items;
    });
  }
);

onMounted(() => {
  channel.value = "CTP";
});

const tableData = computed(() => {
  const date = moment(selectedMonth.value);
  const arr = [];
  const endDate = date.endOf("month").date();
  for (let i = 1; i <= endDate; i++) {
    const day = date.date(i);
    const obj = {
      date: day.format("YYYY-MM-DD"),
      dueDateObjects: optionContracts.value.filter(
        (item: ContractSimpleInfo) => item.dueDate === day.format("YYYYMMDD")
      )
    };
    arr.push(obj);
  }
  return arr;
});
</script>

<template>
  <SmartLayout>
    <template v-if="isMobile" #header>
      <el-select v-model="channel" class="w-[160px] mr-[10px]">
        <el-option
          v-for="(item, i) in metadataStore.marketChannels"
          :key="i"
          :label="item"
          :value="item"
        />
      </el-select>
      <el-date-picker v-model="selectedMonth" type="month" placeholder="选择月" />
    </template>
    <template v-else #header>
      <el-form :inline="true" class="demo-form-inline">
        <el-form-item :label="t('optionsCalendar.channel')">
          <el-select v-model="channel" :style="{ width: '160px' }">
            <el-option
              v-for="(item, i) in metadataStore.marketChannels"
              :key="i"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('optionsCalendar.selectMonth')">
          <el-date-picker v-model="selectedMonth" type="month" placeholder="选择月" />
        </el-form-item>
      </el-form>
    </template>
    <el-table
      :data="tableData"
      stripe
      style="width: 100%"
      :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`"
    >
      <el-table-column prop="date" :label="t('optionsCalendar.calendarDay')" width="100" />
      <el-table-column :label="t('optionsCalendar.dueDateItem')">
        <template #default="scope">
          <el-tag
            v-for="(item, i) in scope.row.dueDateObjects"
            :key="i"
            class="ml-1"
            type="warning"
          >
            {{ item.name }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>
  </SmartLayout>
</template>
