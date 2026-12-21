<script setup lang="ts">
import rlApi from "@/api/rl";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import AddFill from "@iconify-icons/ri/add-circle-line";
import moment from "moment";
import type { RLTrainingStatus, RLTrainingTaskVO } from "types/rl";
import { computed, onMounted, onUnmounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import SmartLayout from "../../SmartLayout.vue";
import TaskCreateDialog from "./components/TaskCreateDialog.vue";

defineOptions({
  name: "RLTraining"
});

const { t } = useI18n();
const router = useRouter();
const tradePanelStore = useTradePanelStoreHook();

const tasks = ref<RLTrainingTaskVO[]>([]);
const createDialogVisible = ref(false);

const statusTagType = (status: RLTrainingStatus) => {
  return {
    CREATED: "info",
    LOADING: "warning",
    READY: "success",
    RUNNING: "primary",
    PAUSED: "warning",
    FINISHED: "success",
    FAILED: "danger"
  }[status] as "info" | "primary" | "warning" | "success" | "danger";
};

const progressOf = (row: RLTrainingTaskVO) => {
  if (!row.totalRounds) return 0;
  return Math.round((row.currentRound / row.totalRounds) * 100);
};

const progressStatus = (row: RLTrainingTaskVO) => {
  if (row.status === "FINISHED") return "success";
  if (row.status === "FAILED") return "exception";
  return "";
};

const hasActiveTask = computed(() =>
  tasks.value.some(task => task.status === "RUNNING" || task.status === "LOADING")
);

const fetchTasks = () => {
  rlApi.findAllTasks().then((data: RLTrainingTaskVO[]) => {
    tasks.value = data;
  });
};

/**
 * 操作防重复提交：同一任务的同一操作在请求返回前忽略再次点击（按钮同时进入 loading 态）。
 * 请求结束后无论成败都会复位（失败提示由 HTTP 拦截器统一弹出）。
 */
const pending = reactive(new Set<string>());

const runAction = (row: RLTrainingTaskVO, action: string, fn: () => Promise<unknown>) => {
  const key = `${row.taskId}:${action}`;
  if (pending.has(key)) return;
  pending.add(key);
  fn()
    .then(fetchTasks)
    .finally(() => pending.delete(key));
};

const isPending = (row: RLTrainingTaskVO, action: string) => pending.has(`${row.taskId}:${action}`);

let timer: ReturnType<typeof setInterval>;
onMounted(() => {
  fetchTasks();
  timer = setInterval(() => {
    if (hasActiveTask.value) {
      fetchTasks();
    }
  }, 3000);
});

onUnmounted(() => {
  clearInterval(timer);
});

const handleDetail = (row: RLTrainingTaskVO) => {
  router.push({ path: "/module/rl/training/detail", query: { taskId: row.taskId } });
};

const handleLoadData = (row: RLTrainingTaskVO) => {
  runAction(row, "loadData", () => rlApi.loadData(row.taskId));
};

const handleStart = (row: RLTrainingTaskVO) => {
  runAction(row, "start", () => rlApi.startTask(row.taskId));
};

const handlePause = (row: RLTrainingTaskVO) => {
  runAction(row, "pause", () => rlApi.pauseTask(row.taskId));
};

const handleResume = (row: RLTrainingTaskVO) => {
  runAction(row, "resume", () => rlApi.resumeTask(row.taskId));
};

const handleRetry = (row: RLTrainingTaskVO) => {
  runAction(row, "retry", () => rlApi.retryTask(row.taskId));
};

const handleStop = (row: RLTrainingTaskVO) => {
  runAction(row, "stop", () => rlApi.stopTask(row.taskId));
};

const handleDelete = (row: RLTrainingTaskVO) => {
  runAction(row, "delete", () => rlApi.deleteTask(row.taskId));
};
</script>

<template>
  <SmartLayout>
    <template #header>
      <div class="w-full flex justify-between mb-4">
        <h3 class="mx-2">{{ t("menu.rlTraining") }}</h3>
        <div class="flex mr-[10px]">
          <el-button
            id="btnNewRLTask"
            :icon="useRenderIcon(AddFill)"
            @click="createDialogVisible = true"
          >
            {{ t("rl.title.createTask") }}
          </el-button>
        </div>
      </div>
    </template>
    <template #default>
      <el-table
        border
        :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`"
        :data="tasks"
        :row-key="row => row.taskId"
      >
        <el-table-column :label="t('rl.field.strategyModel')" min-width="200px" align="center">
          <template #default="scope">
            {{ scope.row.strategyName }} / {{ scope.row.modelName }}
            <el-tag class="ml-1" size="small" effect="plain">v{{ scope.row.targetVersion }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.field.contracts')" width="100px" align="center">
          <template #default="scope">
            {{ scope.row.contracts.length }}
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.field.status')" width="120px" align="center">
          <template #default="scope">
            <el-tag :type="statusTagType(scope.row.status)">
              {{ t(`rl.statusOpt.${scope.row.status}`) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.field.progress')" min-width="180px" align="center">
          <template #default="scope">
            <el-progress
              class="ml-2"
              :percentage="progressOf(scope.row)"
              :status="progressStatus(scope.row)"
            >
              <span>{{ scope.row.currentRound }} / {{ scope.row.totalRounds }}</span>
            </el-progress>
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.metric.avgReward')" width="110px" align="center">
          <template #default="scope">
            {{ !scope.row.latestAvgReward ? "-" : scope.row.latestAvgReward.toFixed(2) }}
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.metric.loss')" width="110px" align="center">
          <template #default="scope">
            {{ !scope.row.latestLoss ? "-" : scope.row.latestLoss.toFixed(4) }}
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.field.createdAt')" width="170px" align="center">
          <template #default="scope">
            {{ moment(scope.row.createdAt).format("YYYY-MM-DD HH:mm:ss") }}
          </template>
        </el-table-column>
        <el-table-column :label="t('rl.actions')" width="320px" align="center" fixed="right">
          <template #default="scope">
            <el-button size="small" @click="handleDetail(scope.row)">
              {{ t("rl.action.detail") }}
            </el-button>
            <span v-if="scope.row.status === 'LOADING'" class="ml-2">
              {{
                t("rl.dataProgress", {
                  loaded: scope.row.dataLoadedContracts ?? 0,
                  total: scope.row.contracts.length
                })
              }}
            </span>
            <el-button
              v-else-if="scope.row.status === 'CREATED'"
              size="small"
              type="primary"
              :loading="isPending(scope.row, 'loadData')"
              @click="handleLoadData(scope.row)"
            >
              {{ t("rl.action.loadData") }}
            </el-button>
            <el-button
              v-else-if="scope.row.status === 'READY'"
              size="small"
              type="success"
              :loading="isPending(scope.row, 'start')"
              @click="handleStart(scope.row)"
            >
              {{ t("rl.action.start") }}
            </el-button>
            <el-button
              v-else-if="scope.row.status === 'RUNNING'"
              size="small"
              type="warning"
              :loading="isPending(scope.row, 'pause')"
              @click="handlePause(scope.row)"
            >
              {{ t("rl.action.pause") }}
            </el-button>
            <el-button
              v-else-if="scope.row.status === 'PAUSED'"
              size="small"
              type="primary"
              :loading="isPending(scope.row, 'resume')"
              @click="handleResume(scope.row)"
            >
              {{ t("rl.action.resume") }}
            </el-button>
            <el-popconfirm
              v-else-if="scope.row.status === 'FAILED'"
              class="box-item"
              :title="t('rl.confirmRetry')"
              placement="bottom-end"
              @confirm="handleRetry(scope.row)"
            >
              <template #reference>
                <el-button size="small" type="warning" :loading="isPending(scope.row, 'retry')">
                  {{ t("rl.action.retry") }}
                </el-button>
              </template>
            </el-popconfirm>
            <el-popconfirm
              v-if="['RUNNING', 'PAUSED'].includes(scope.row.status)"
              class="box-item"
              :title="t('rl.confirmStop', { taskId: scope.row.taskId })"
              placement="bottom-end"
              @confirm="handleStop(scope.row)"
            >
              <template #reference>
                <el-button size="small" type="danger" :loading="isPending(scope.row, 'stop')">
                  {{ t("rl.action.stop") }}
                </el-button>
              </template>
            </el-popconfirm>
            <el-popconfirm
              v-if="['CREATED', 'READY', 'FINISHED', 'FAILED'].includes(scope.row.status)"
              class="box-item"
              :title="t('rl.confirmDelete', { taskId: scope.row.taskId })"
              placement="bottom-end"
              @confirm="handleDelete(scope.row)"
            >
              <template #reference>
                <el-button size="small" type="danger" :loading="isPending(scope.row, 'delete')">
                  {{ t("rl.action.delete") }}
                </el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #popups>
      <TaskCreateDialog v-model:visible="createDialogVisible" @saved="fetchTasks" />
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
