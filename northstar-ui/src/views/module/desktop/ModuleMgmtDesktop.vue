<script setup lang="ts">
import { useModuleStoreHook } from "@/store/modules/module";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { ElMessageBox } from "element-plus";
import { ModuleVO } from "types/northstar";
import { ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import ModuleMgmtActions from "../components/ModuleMgmtActions.vue";
import moduleApi from "@/api/module";
import { ElLoading } from "element-plus";

const props = defineProps({
  data: {
    type: Array<ModuleVO>,
    default: () => []
  }
});
const emit = defineEmits(["edit", "copy"]);
const router = useRouter();
const moduleStore = useModuleStoreHook();
const tradePanelStore = useTradePanelStoreHook();
const { t } = useI18n();
const selections = ref<ModuleVO[]>();

const handleSelectionChange = (items: ModuleVO[]) => {
  selections.value = items;
};

const handleEnableModule = (item: ModuleVO) => {
  if (selections.value?.length) {
    selections.value.forEach(vo => {
      moduleApi.enable(vo.description.name);
    });
  }
  moduleApi.enable(item.description.name);
};

const handleDisableModule = (item: ModuleVO) => {
  if (selections.value?.length) {
    selections.value.forEach(vo => {
      moduleApi.disable(vo.description.name);
    });
  }
  moduleApi.disable(item.description.name);
};

const handleEditModule = (item: ModuleVO) => {
  emit("edit", item);
};

const handleCopyModule = (item: ModuleVO) => {
  emit("copy", item);
};

const handleRemoveModule = (item: ModuleVO) => {
  ElMessageBox.confirm(t("message.confirmDelModule", { moduleName: item.description.name }), "", {
    type: "warning"
  }).then(() => {
    moduleApi.remove(item.description.name);
  });
};

const handleResetModule = (item: ModuleVO) => {
  ElMessageBox.confirm(t("message.confirmResetModule", { moduleName: item.description.name }), "", {
    type: "warning"
  }).then(async () => {
    const loading = ElLoading.service({
      lock: true,
      text: "Loading",
      background: "rgba(0, 0, 0, 0.7)"
    });
    try {
      await moduleApi.update(item.description, true);
    } finally {
      loading.close();
    }
  });
};

const viewRuntime = (item: ModuleVO) => {
  moduleStore.currentModule = item;
  router.push({ name: "ModuleRuntimeDesktop" });
};

const viewLogging = (item: ModuleVO) => {
  moduleStore.currentModule = item;
  router.push({ name: "ModuleLogViewer", query: { moduleName: item.description.name } });
};
</script>
<template>
  <el-table
    border
    :height="`calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`"
    :data="props.data"
    highlight-current-row
    :row-key="row => row.description.name"
    @selection-change="handleSelectionChange"
  >
    <el-table-column type="index" width="50" align="center" />
    <el-table-column type="selection" width="40" align="center" reserve-selection />
    <el-table-column prop="description.name" :label="t('module.name')" align="center" />
    <el-table-column prop="description.type" :label="t('module.type')" width="100px" align="center">
      <template #default="scope">
        {{
          {
            SPECULATION: t("module.typeVal.spec"),
            ARBITRAGE: t("module.typeVal.arbit")
          }[scope.row.description.type]
        }}
      </template>
    </el-table-column>
    <el-table-column
      prop="description.usage"
      :label="t('module.usage')"
      width="90px"
      align="center"
    >
      <template #default="scope">
        {{
          {
            PLAYBACK: t("module.usageVal.playback"),
            UAT: t("module.usageVal.uat"),
            PROD: t("module.usageVal.prod")
          }[scope.row.description.usage]
        }}
      </template>
    </el-table-column>
    <el-table-column
      prop="description.strategySetting.name"
      :label="t('module.strategy')"
      align="center"
    />
    <el-table-column
      prop="description.closingPolicy"
      :label="t('module.closingPolicy')"
      width="90px"
      align="center"
    >
      <template #default="scope">
        <el-tooltip
          class="box-item"
          effect="dark"
          :content="`${{ FIRST_IN_FIRST_OUT: t('module.closingPolicyVal.FIFO'), FIRST_IN_LAST_OUT: t('module.closingPolicyVal.FILO'), CLOSE_PASSED_HEGDE_TODAY: t('module.closingPolicyVal.CPHT') }[scope.row.description.closingPolicy]}`"
          placement="top-start"
        >
          {{
            {
              FIRST_IN_FIRST_OUT: "FIFO",
              FIRST_IN_LAST_OUT: "FILO",
              CLOSE_PASSED_HEGDE_TODAY: "CPHT"
            }[scope.row.description.closingPolicy]
          }}
        </el-tooltip>
      </template>
    </el-table-column>
    <el-table-column :label="t('module.accounts')" align="center">
      <template #default="scope">{{ scope.row.description.bindedAccounts.join(",") }}</template>
    </el-table-column>
    <el-table-column prop="" :label="t('module.contracts')" align="center">
      <template #default="scope">{{
        scope.row.description.bindedContracts.map(item => item.name).join(",")
      }}</template>
    </el-table-column>
    <el-table-column :label="t('module.state')" width="100px" align="center">
      <template #default="scope">
        <el-tag
          :type="
            scope.row.state.includes('ERROR')
              ? 'danger'
              : scope.row.state.includes('HOLDING')
                ? 'warning'
                : 'info'
          "
        >
          {{
            {
              ERROR: t("module.holdingVal.error"),
              EMPTY: t("module.holdingVal.empty"),
              HOLDING_LONG: t("module.holdingVal.long"),
              HOLDING_SHORT: t("module.holdingVal.short"),
              EMPTY_HEDGE: t("module.holdingVal.netEmpty"),
              HOLDING_HEDGE: t("module.holdingVal.hedging"),
              PLACING_ORDER: t("module.holdingVal.pending"),
              PENDING_ORDER: t("module.holdingVal.pending"),
              RETRIEVING_FOR_CANCEL: t("module.holdingVal.pending")
            }[scope.row.state]
          }}
        </el-tag>
      </template>
    </el-table-column>
    <el-table-column :label="t('module.enabled')" width="100px" align="center">
      <template #default="scope">
        <el-tag v-if="scope.row.enabled" type="success" disable-transitions>{{
          t("module.enableVal.enabled")
        }}</el-tag>
        <el-tag v-else type="danger" disable-transitions>{{
          t("module.enableVal.disabled")
        }}</el-tag>
      </template>
    </el-table-column>
    <el-table-column :label="t('module.actions')" width="80px" align="center">
      <template #default="scope">
        <ModuleMgmtActions
          :item="scope.row"
          :batch-mode="selections?.length > 1"
          @click-enable="() => handleEnableModule(scope.row)"
          @click-disable="() => handleDisableModule(scope.row)"
          @click-copy="() => handleCopyModule(scope.row)"
          @click-edit="() => handleEditModule(scope.row)"
          @click-runtime="() => viewRuntime(scope.row)"
          @click-logging="() => viewLogging(scope.row)"
          @click-reset="() => handleResetModule(scope.row)"
          @click-remove="() => handleRemoveModule(scope.row)"
        />
      </template>
    </el-table-column>
  </el-table>
</template>
<style lang="scss" scoped>
.el-table {
  --el-table-header-bg-color: #181818 !important;
  --el-table-tr-bg-color: #181818 !important;
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}
</style>
