<script setup lang="ts">
import moduleApi from "@/api/module";
import TradeIcon from "@/assets/svg/trade.svg?component";
import HoldingsDataGrid from "@/layout/components/lay-trade/components/HoldingsDataGrid.vue";
import { useModuleStoreHook } from "@/store/modules/module";
import { message } from "@/utils/message";
import SmartLayout from "@/views/SmartLayout.vue";
import moment from "moment";
import {
  ContractChartDescription,
  ModuleDealRecordVO,
  ModuleMockTradeDTO,
  ModuleRuntimeVO
} from "types/northstar";
import { computed, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";

const { t, locale } = useI18n();
const router = useRouter();
const moduleStore = useModuleStoreHook();
const chartDescription = ref<ContractChartDescription[]>();
const dealRecords = ref<ModuleDealRecordVO[]>([]);
const moduleRt = ref<ModuleRuntimeVO>();
const loadData = () => {
  const req1 = moduleApi
    .moduleDealRecords(moduleStore.currentModule.description.name)
    .then(result => (dealRecords.value = result));
  const req2 = moduleApi
    .moduleRuntime(moduleStore.currentModule.description.name)
    .then(rt => (moduleRt.value = rt));
  return Promise.all([req1, req2]);
};

onMounted(() => {
  if (!moduleStore.currentModule) {
    message(t("message.chooseAModuleFirst"), { type: "warning" });
    router.push({ name: "ModuleManagement" });
    return;
  }
  loadData();
});

const moduleContracts = computed(() => {
  if (!moduleStore.currentModule) {
    return [];
  }
  return moduleStore.currentModule.description.bindedContracts;
});

/* 模组信息相关 */
const manualTradeFormVisible = ref(false);
const mockTradeRef = ref<ModuleMockTradeDTO>({
  moduleName: "",
  item: null,
  price: 0,
  volume: 1,
  direction: "",
  offsetFlag: ""
});

watch(
  () => manualTradeFormVisible.value,
  val => (mockTradeRef.value.item = moduleContracts.value[0])
);

const actOfMockTrade = ref("BK");
const accRuntime = computed(() => moduleRt.value?.accountRt);

const closedTrades = computed(() => {
  return dealRecords.value?.length || 0;
});

const winRate = computed(() => {
  const wins = dealRecords.value?.filter(r => r.profit > 0) || [];
  return (100 * wins.length) / closedTrades.value;
});

const annualizedReturn = computed(() => {
  if (!accRuntime.value || accRuntime.value?.initBalance === 0 || dealRecords.value?.length === 0) {
    return 0;
  }
  const totalReturnRate = (100 * accRuntime.value.netPL) / accRuntime.value.initBalance;
  const start = moment(dealRecords.value[0].openTimestamp);
  const end = moment(dealRecords.value[dealRecords.value.length - 1].closeTimestamp);
  const days = Math.abs(parseInt(moment.duration(start.diff(end)).asDays()));
  return (365 * totalReturnRate) / days;
});
const profitLossRatio = computed(() => {
  const wins = dealRecords.value?.filter(r => r.profit > 0) || [];
  const losses = dealRecords.value?.filter(r => r.profit <= 0) || [];
  if (closedTrades.value == 0) return 0;
  const avgProfit = wins.reduce((sum, item) => sum + item.profit, 0) / wins.length;
  const avgLoss = losses.reduce((sum, item) => sum + item.profit, 0) / losses.length;
  return avgProfit / Math.abs(avgLoss);
});

const modulePositions = computed(() => {
  return accRuntime.value?.modulePositions;
});

const canBuyClose = computed(() => {
  if (!mockTradeRef.value.item) {
    return false;
  }
  const contractId = mockTradeRef.value.item.id;
  return modulePositions.value
    .filter(p => p.contractId === contractId)
    .filter(p => p.dir === "PD_Short")
    .filter(p => parseInt(p.available) > 0).length;
});

const canSellClose = computed(() => {
  if (!mockTradeRef.value.item) {
    return false;
  }
  const contractId = mockTradeRef.value.item.id;
  return modulePositions.value
    .filter(p => p.contractId === contractId)
    .filter(p => p.dir === "PD_Long")
    .filter(p => parseInt(p.available) > 0).length;
});

const submitMockTrade = () => {
  mockTradeRef.value.moduleName = moduleStore.currentModule.description.name;
  mockTradeRef.value.direction = actOfMockTrade.value.startsWith("B") ? "D_Buy" : "D_Sell";
  mockTradeRef.value.offsetFlag = actOfMockTrade.value.endsWith("K") ? "OF_Open" : "OF_Close";
  moduleApi.submitMockTrade(mockTradeRef.value).then(() => {
    loadData();
    manualTradeFormVisible.value = false;
  });
};
/* 模组信息相关 */
</script>
<template>
  <SmartLayout>
    <template #header>
      <div class="flex flex-row justify-between w-full">
        <h3>
          {{ t("moduleRt.title", { moduleName: moduleStore.currentModule?.description.name }) }}
        </h3>
        <div>
          <el-tag class="mr-1 mt-1">{{ t("module.enableVal.disabled") }}</el-tag>
          <el-tag
            id="txtModuleState"
            class="mr-1 mt-1"
            :type="moduleStore.currentModule?.state.includes('EMPTY') ? 'info' : 'warning'"
          >
            {{
              {
                EMPTY: t("module.holdingVal.empty"),
                EMPTY_HEDGE: t("module.holdingVal.netEmpty"),
                HOLDING_LONG: t("module.holdingVal.long"),
                HOLDING_SHORT: t("module.holdingVal.short"),
                HOLDING_HEDGE: t("module.holdingVal.hedging")
              }[moduleStore.currentModule?.state] || t("module.holdingVal.pending")
            }}
          </el-tag>
        </div>
      </div>
    </template>
    <template #default>
      <div class="h-full flex flex-col">
        <div class="flex w-full flex-wrap">
          <el-statistic
            id="txtInitBalance"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.initBalance')"
            :value="accRuntime?.initBalance"
          />
          <el-statistic
            id="txtAvailable"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.available')"
            :value="accRuntime?.available"
          />
          <el-statistic
            :title="t('moduleRt.overview.marginUtilized')"
            class="min-w-[100px] flex-1"
            :value="accRuntime?.marginUtilized"
          />
          <el-statistic
            id="txtBalance"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.balance')"
            :value="accRuntime?.balance"
          />
          <el-statistic
            id="txtNetPL"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.netProfitLoss')"
            :value="accRuntime?.netPL"
          />
          <el-statistic
            id="txtRealizedPL"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.realizedProfitLoss')"
            :value="accRuntime?.realizedPL"
          />
          <el-statistic
            id="txtUnrealizedPL"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.unrealizedProfitLoss')"
            :value="accRuntime?.unrealizedPL"
          />
          <el-statistic
            id="txtTotalFees"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.totalFees')"
            :value="accRuntime?.totalFees"
          />
          <el-statistic
            id="txtTrades"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.trades')"
            :value="closedTrades"
          />
          <el-statistic
            id="txtWinRate"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.winRate')"
            :value="Number(winRate)"
          >
            <template #suffix> % </template>
          </el-statistic>
          <el-statistic
            id="txtPLRatio"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.profitLossRatio')"
            :value="profitLossRatio"
          >
            <template #suffix> / 1</template>
          </el-statistic>
          <el-statistic
            id="txtAnnualizedReturn"
            class="min-w-[100px] flex-1"
            :title="t('moduleRt.overview.annualizedReturn')"
            :value="annualizedReturn"
          >
            <template #suffix> % </template>
          </el-statistic>
          <el-statistic
            id="txtMaxDrawdown"
            class="min-w-[80px] flex-1"
            :title="t('moduleRt.overview.maxDrawdown')"
            :value="accRuntime?.maxDrawdown"
          />
          <el-statistic
            id="txtMaxDrawdown%"
            class="min-w-[80px] flex-1"
            :title="t('moduleRt.overview.maxDrawdownRate')"
            :value="accRuntime?.maxDrawdownRate"
          >
            <template #suffix> % </template>
          </el-statistic>
          <div class="min-w-[80px] flex-1 el-statistic">
            <div class="el-statistic__head">
              {{ t("moduleRt.adjustment.title") }}
            </div>
            <div class="el-statistic__content">
              <el-button
                id="btnManualAdjustment"
                size="small"
                class="link-btn !text-white mt-1"
                :title="t('moduleRt.adjustment.title')"
                @click="() => (manualTradeFormVisible = !manualTradeFormVisible)"
              >
                <TradeIcon />
              </el-button>
            </div>
          </div>
        </div>
        <div class="flex-1 overflow-hidden mt-4">
          <HoldingsDataGrid id="tblModulePosition" :data="modulePositions" />
        </div>
      </div>
    </template>
    <template #popups>
      <el-dialog
        v-model="manualTradeFormVisible"
        width="280px"
        :title="t('moduleRt.adjustment.title')"
      >
        <el-form v-model="mockTradeRef" label-width="80px">
          <el-form-item :label="t('module.contracts')">
            <el-select id="optMockTradeItem" v-model="mockTradeRef.item" value-key="id">
              <el-option
                v-for="(item, i) in moduleContracts"
                :key="i"
                :label="locale === 'zh' ? item.name : item.symbol"
                :value="item"
              />
            </el-select>
          </el-form-item>
          <el-form-item prop="act" :label="t('module.actions')">
            <el-select id="optMockTradeAction" v-model="actOfMockTrade">
              <el-option :label="t('moduleRt.adjustment.bk')" value="BK" />
              <el-option :label="t('moduleRt.adjustment.sk')" value="SK" />
              <el-option :disabled="!canBuyClose" :label="t('moduleRt.adjustment.bp')" value="BP" />
              <el-option
                :disabled="!canSellClose"
                :label="t('moduleRt.adjustment.sp')"
                value="SP"
              />
            </el-select>
          </el-form-item>
          <el-form-item prop="price" :label="t('tradePanel.price')">
            <el-input
              id="txtMockTradePrice"
              v-model="mockTradeRef.price"
              type="number"
              @click="e => e.target.select()"
            />
          </el-form-item>
          <el-form-item prop="volume" :label="t('tradePanel.volume')">
            <el-input
              id="txtMockTradeVolume"
              v-model="mockTradeRef.volume"
              type="number"
              @click="e => e.target.select()"
            />
          </el-form-item>
        </el-form>
        <template #footer>
          <div class="dialog-footer">
            <el-button @click="manualTradeFormVisible = false">{{ t("action.cancel") }}</el-button>
            <el-button type="primary" @click="submitMockTrade">
              {{ t("action.confirm") }}
            </el-button>
          </div>
        </template>
      </el-dialog>
    </template>
  </SmartLayout>
</template>
