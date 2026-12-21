<script setup lang="ts">
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import AddFill from "@iconify-icons/ri/add-circle-line";
import GoBack from "@iconify-icons/ri/arrow-go-back-line";
import Refresh from "@iconify-icons/ri/refresh-line";
import { BacktestModuleVO, ExplorerTaskDescription, ExplorerTaskVO } from "types/northstar";
import { computed, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import SettingsForm from "./components/SettingsForm.vue";
import TradeDetailsView from "./components/TradeDetailsView.vue";
import strategyExplorerApi from "@/api/strategyExplorer";

defineOptions({
  name: "StrategyExplorer"
});

const tradePanelStore = useTradePanelStoreHook();
const { t } = useI18n();
const searchValue = ref("");
const settingsFormVisible = ref(false);
const tradeDetailsViewVisible = ref(false);
const mode = ref("task");
const curTask = ref();
const curModule = ref();
const tasks = ref<ExplorerTaskVO[]>([]);
const taskDetails = ref<BacktestModuleVO[]>([]);

const visibleTasks = computed(() => {
  if (!searchValue.value) {
    return tasks.value;
  }
  return tasks.value.filter(task =>
    task.description.taskName.toLowerCase().includes(searchValue.value.toLowerCase())
  );
});
onMounted(() => {
  const refreshTask = () => {
    strategyExplorerApi.getTasks().then((data: ExplorerTaskVO[]) => {
      tasks.value = data;
    });

    setTimeout(refreshTask, 5000);
  };

  refreshTask();
});

const handleSettings = row => {
  settingsFormVisible.value = true;
  curTask.value = row.description;
};

const handleTradeDetails = row => {
  tradeDetailsViewVisible.value = true;
  curModule.value = row;
};

const handleDetails = row => {
  mode.value = "details";
  curTask.value = row;
  handleRefresh();
};

const handleRefresh = () => {
  strategyExplorerApi
    .getTaskDetails(curTask.value.description.taskName)
    .then((data: BacktestModuleVO[]) => {
      taskDetails.value = data;
    });
};

const handleGoBack = () => {
  mode.value = "task";
};

const handleSave = (data: ExplorerTaskDescription) => {
  settingsFormVisible.value = false;
  strategyExplorerApi.createTask(data).then((data: ExplorerTaskVO[]) => {
    tasks.value = data;
  });
};

const handleBacktest = (row: ExplorerTaskVO) => {
  strategyExplorerApi.runTask(row.description.taskName);
  row.progress = 1;
};

const handleRemove = (row: ExplorerTaskVO) => {
  strategyExplorerApi.removeTask(row.description.taskName).then((data: ExplorerTaskVO[]) => {
    tasks.value = data;
  });
};
</script>

<template>
  <SmartLayout>
    <template #header>
      <div v-if="mode === 'details'" class="w-full flex justify-between mb-4">
        <h3 class="mx-2">{{ t("strategyExplorer.action.testReport") }}</h3>
        <div class="flex mr-[10px]">
          <el-button id="btnRefresh" :icon="useRenderIcon(Refresh)" @click="handleRefresh">
            {{ t("action.refresh") }}
          </el-button>
          <el-button id="btnBack" :icon="useRenderIcon(GoBack)" @click="handleGoBack">
            {{ t("action.back") }}
          </el-button>
        </div>
      </div>
      <div v-else class="w-full flex justify-between mb-4">
        <div class="flex mr-[10px]">
          <el-button id="btnNewTask" :icon="useRenderIcon(AddFill)" @click="handleSettings">
            {{ t("action.create") }}
          </el-button>
        </div>

        <el-input
          v-model="searchValue"
          style="width: 300px"
          :placeholder="t('strategyExplorer.filterPlaceholder')"
          clearable
        >
          <template #suffix>
            <el-icon class="el-input__icon">
              <IconifyIconOffline v-show="searchValue.length === 0" icon="ri:search-line" />
            </el-icon>
          </template>
        </el-input>
      </div>
    </template>
    <template #default>
      <el-table
        v-if="mode === 'details'"
        border
        :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`"
        :data="taskDetails"
        :row-key="row => row.moduleName"
      >
        <el-table-column
          prop="moduleName"
          :label="t('strategyExplorer.moduleName')"
          width="300px"
          align="center"
        />
        <el-table-column
          prop="contract.name"
          :label="t('strategyExplorer.contract')"
          min-width="100px"
          align="center"
        />
        <el-table-column
          prop="tradeSize"
          :label="t('strategyExplorer.tradeSize')"
          width="100px"
          align="center"
        />
        <el-table-column prop="balance" :label="t('strategyExplorer.balance')" align="center">
          <template #default="scope"> {{ scope.row.balance.toFixed(0) }} </template>
        </el-table-column>
        <el-table-column
          prop="totalTrades"
          :label="t('strategyExplorer.trades')"
          width="90px"
          align="center"
        />
        <el-table-column
          prop="transactionFees"
          :label="t('strategyExplorer.fees')"
          width="120px"
          align="center"
        />
        <el-table-column
          prop="unrealizedProfit"
          :label="t('strategyExplorer.unrealizedProfit')"
          min-width="100px"
          align="center"
        >
          <template #default="scope"> {{ scope.row.unrealizedProfit.toFixed(0) }} </template>
        </el-table-column>
        <el-table-column
          prop="realizedProfit"
          :label="t('strategyExplorer.realizedProfit')"
          min-width="100px"
          align="center"
        >
          <template #default="scope"> {{ scope.row.realizedProfit.toFixed(0) }} </template>
        </el-table-column>
        <el-table-column
          prop="annualizedReturn"
          sortable
          :label="t('strategyExplorer.annualizedReturn')"
          width="120px"
          align="center"
        >
          <template #default="scope">
            {{ (scope.row.annualizedReturn * 100).toFixed(0) }}%
          </template>
        </el-table-column>
        <el-table-column
          prop="profitLossRatio"
          sortable
          width="110px"
          :label="t('strategyExplorer.profitLossRatio')"
          align="center"
        >
          <template #default="scope">
            {{
              scope.row.profitLossRatio === null
                ? "-"
                : scope.row.profitLossRatio.toFixed(1) + " / 1"
            }}
          </template>
        </el-table-column>
        <el-table-column
          prop="winRate"
          sortable
          width="100px"
          :label="t('strategyExplorer.winRate')"
          align="center"
        >
          <template #default="scope"> {{ (scope.row.winRate * 100).toFixed(0) }}% </template>
        </el-table-column>
        <el-table-column
          prop="maxDrawdown"
          :label="t('strategyExplorer.maxDrawdown')"
          width="110px"
          align="center"
        >
          <template #default="scope">
            {{ scope.row.maxDrawdown.toFixed(0) }} ({{
              scope.row.maxDrawdownPercentage.toFixed(0)
            }}%)</template
          >
        </el-table-column>
        <el-table-column :label="t('strategyExplorer.actions')" width="120px" align="center">
          <template #default="scope">
            <el-button @click="handleTradeDetails(scope.row)">{{
              t("strategyExplorer.action.tradeDetails")
            }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-table
        v-else
        border
        :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`"
        :data="visibleTasks"
        :row-key="row => row.description.taskName"
      >
        <el-table-column
          prop="description.taskName"
          :label="t('strategyExplorer.taskName')"
          align="center"
        />
        <el-table-column
          prop="description.strategySetting.name"
          :label="t('strategyExplorer.strategy')"
          align="center"
        />
        <el-table-column
          prop="description.preloadFrom"
          :label="t('strategyExplorer.preloadFrom')"
          width="160px"
          align="center"
        />
        <el-table-column
          prop="description.startDate"
          :label="t('strategyExplorer.testStart')"
          width="160px"
          align="center"
        />
        <el-table-column
          prop="description.endDate"
          :label="t('strategyExplorer.testEnd')"
          width="160px"
          align="center"
        />
        <el-table-column :label="t('strategyExplorer.progress')" align="center">
          <template #default="scope">
            <el-progress class="ml-2" :percentage="scope.row.progress" />
          </template>
        </el-table-column>
        <el-table-column :label="t('strategyExplorer.actions')" width="400px" align="center">
          <template #default="scope">
            <el-button @click="handleSettings(scope.row)">{{
              t("strategyExplorer.action.settings")
            }}</el-button>
            <el-button :disabled="scope.row.progress > 0" @click="handleBacktest(scope.row)">{{
              t("strategyExplorer.action.backtest")
            }}</el-button>
            <el-popconfirm
              class="box-item"
              :title="t('message.confirmRemove')"
              placement="bottom-end"
              @confirm="handleRemove(scope.row)"
            >
              <template #reference>
                <el-button>{{ t("strategyExplorer.action.remove") }}</el-button>
              </template>
            </el-popconfirm>
            <el-button @click="handleDetails(scope.row)">{{
              t("strategyExplorer.action.testReport")
            }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #popups>
      <SettingsForm v-model:visible="settingsFormVisible" :data="curTask" @save="handleSave" />
      <TradeDetailsView v-model:visible="tradeDetailsViewVisible" :module="curModule" />
    </template>
  </SmartLayout>
</template>

<style scoped lang="scss">
.el-table {
  --el-table-header-bg-color: #181818 !important;
  --el-table-tr-bg-color: #181818 !important;
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}
</style>
