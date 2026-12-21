<script setup lang="ts">
import { useModuleStoreHook } from "@/store/modules/module";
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
const moduleStore = useModuleStoreHook();
const router = useRouter();
const { t } = useI18n();
const selections = ref<ModuleVO[]>();

const handleEnableModule = (item: ModuleVO) => {
  if (selections.value?.length) {
    selections.value.forEach(vo => {
      moduleApi.enable(vo.description.name);
    });
  } else {
    moduleApi.enable(item.description.name);
  }
};

const handleDisableModule = (item: ModuleVO) => {
  if (selections.value?.length) {
    selections.value.forEach(vo => {
      moduleApi.disable(vo.description.name);
    });
  } else {
    moduleApi.disable(item.description.name);
  }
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
  router.push({ name: "ModuleRuntimeMobile" });
};

const viewLogging = (item: ModuleVO) => {
  router.push({ name: "ModuleLogViewer", query: { moduleName: item.description.name } });
};
</script>
<template>
  <el-card v-for="(item, i) in props.data" :key="i" class="w-full mb-[16px]">
    <template #header>
      <div class="flex justify-between">
        <div class="flex">
          <span>{{ item.description.name }}</span>
          <el-tag v-if="item.enabled" class="ml-3" type="success" disable-transitions>{{
            t("module.enableVal.enabled")
          }}</el-tag>
          <el-tag v-else class="ml-3" type="danger" disable-transitions>{{
            t("module.enableVal.disabled")
          }}</el-tag>
        </div>
        <ModuleMgmtActions
          :item="item"
          @click-enable="() => handleEnableModule(item)"
          @click-disable="() => handleDisableModule(item)"
          @click-copy="() => handleCopyModule(item)"
          @click-edit="() => handleEditModule(item)"
          @click-runtime="() => viewRuntime(item)"
          @click-logging="() => viewLogging(item)"
          @click-reset="() => handleResetModule(item)"
          @click-remove="() => handleRemoveModule(item)"
        />
      </div>
    </template>
    <el-descriptions size="small" :column="2">
      <el-descriptions-item :label="t('module.strategy')">
        {{ item.description.strategySetting.name }}
      </el-descriptions-item>
      <el-descriptions-item :label="t('module.accounts')">
        {{ item.description.bindedAccounts.join(",") }}
      </el-descriptions-item>
      <el-descriptions-item :label="t('module.state')">
        <el-tag
          :type="
            item.state.includes('ERROR')
              ? 'danger'
              : item.state.includes('HOLDING')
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
            }[item.state]
          }}
        </el-tag>
      </el-descriptions-item>
      <el-descriptions-item :label="t('module.contracts')">
        {{ item.description.bindedContracts.map(item => item.name).join(",") }}
      </el-descriptions-item>
    </el-descriptions>
  </el-card>
</template>
<style>
.el-card__header,
.el-card__body {
  padding: 10px 20px !important;
}
</style>
