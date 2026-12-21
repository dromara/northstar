<script setup lang="ts">
import AgentIcon from "@/assets/svg/automation.svg?component";
import ContractIcon from "@/assets/svg/contract.svg?component";
import InfoIcon from "@/assets/svg/info.svg?component";
import SettingsIcon from "@/assets/svg/settings.svg?component";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { deviceDetection } from "@pureadmin/utils";
import { ExplorerTaskDescription, StrategyMetaInfo } from "types/northstar";
import { computed, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import ContractSelection from "@/components/ContractSelection/index.vue";
import moment from "moment";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  data: {
    type: Object as PropType<ExplorerTaskDescription>,
    default: () => null
  }
});
const emit = defineEmits(["update:visible", "save"]);
const { t } = useI18n();

const metadataStore = useMetadataStoreHook();
const showDemoStrategy = ref(false);
const isVisible = ref(props.visible);

const activeIndex = ref("1");

const defaultSettings: ExplorerTaskDescription = {
  taskName: "",
  initBalance: 20000,
  preloadFrom: moment().subtract(18, "months").format("YYYY-MM-DD"),
  startDate: moment().subtract(12, "months").format("YYYY-MM-DD"),
  endDate: moment().format("YYYY-MM-DD"),
  strategySetting: null,
  contracts: []
};
const form = ref<ExplorerTaskDescription>(Object.assign({}, defaultSettings));

watch(
  () => props.visible,
  val => {
    isVisible.value = val;
    if (props.data) {
      showDemoStrategy.value = true;
    } else {
      showDemoStrategy.value = false;
    }
  }
);

watch(
  () => props.data,
  val => {
    if (val) {
      form.value = val;
    } else {
      form.value = Object.assign({}, defaultSettings);
    }
  }
);

const isMobile = deviceDetection();

const tradeStrategyOptions = computed((): StrategyMetaInfo[] => {
  return metadataStore.strategySettings.filter(
    item => !item.name.includes("示例") || showDemoStrategy.value
  );
});

const onChangeTab = val => {
  activeIndex.value = val;
};
const handleClose = () => {
  isVisible.value = false;
  emit("update:visible", false);
};

const validateSettings = () => {
  let flag = true;
  return flag;
};

const handleSave = () => {
  if (!validateSettings()) {
    return;
  }
  emit("save", form.value);
};
</script>

<template>
  <el-dialog
    id="popModuleForm"
    v-model="isVisible"
    :title="!props.data ? t('strategyExplorer.title.create') : t('strategyExplorer.title.update')"
    :class="['module-dialog']"
    :fullscreen="isMobile"
    @close="handleClose"
  >
    <el-container>
      <el-aside>
        <el-menu :default-active="activeIndex" @select="onChangeTab">
          <el-menu-item id="tabInfo" index="1">
            <SettingsIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{ t("strategyExplorer.taskInfo") }}</span>
            </template>
          </el-menu-item>
          <el-menu-item id="tabStrategy" index="2">
            <AgentIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{ t("module.form.strategy") }}</span>
            </template>
          </el-menu-item>
          <el-menu-item id="tabContracts" index="3">
            <ContractIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{
                t("strategyExplorer.testContracts")
              }}</span>
            </template>
          </el-menu-item>
        </el-menu>
      </el-aside>
      <el-main class="main-compact"
        ><el-form
          :model="form"
          label-width="140px"
          :label-position="`${isMobile ? 'top' : 'right'}`"
          class="module-form"
        >
          <div v-show="activeIndex === '1'">
            <el-form-item prop="taskName" :label="t('strategyExplorer.taskName')">
              <el-input id="txtTaskName" v-model="form.taskName" :maxlength="16" />
            </el-form-item>
            <el-form-item prop="preloadFrom" :label="t('strategyExplorer.preloadFrom')">
              <el-date-picker
                id="txtProloadDate"
                v-model="form.preloadFrom"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                type="date"
              />
            </el-form-item>
            <el-form-item prop="startDate" :label="t('strategyExplorer.testStart')">
              <el-date-picker
                id="txtStartDate"
                v-model="form.startDate"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                type="date"
              />
            </el-form-item>
            <el-form-item prop="endDate" :label="t('strategyExplorer.testEnd')">
              <el-date-picker
                id="txtEndDate"
                v-model="form.endDate"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                type="date"
              />
            </el-form-item>
            <el-form-item prop="initBalance" :title="t('strategyExplorer.initBalanceDetail')">
              <template #label>
                <span>{{ `${t("strategyExplorer.initBalance")}` }}</span>
                <InfoIcon width="20" height="20" />
              </template>
              <el-input id="txtInitBalance" v-model="form.initBalance" type="number" />
            </el-form-item>
          </div>
          <div v-show="activeIndex === '2'">
            <el-form-item :label="t('module.form.strategy')">
              <el-select
                id="optStrategy"
                v-model="form.strategySetting"
                filterable
                value-key="name"
              >
                <el-option
                  v-for="(p, i) in tradeStrategyOptions"
                  :key="i"
                  :label="p.name"
                  :value="p"
                />
              </el-select>
            </el-form-item>
            <el-form-item v-for="(param, i) in form.strategySetting?.settings" :key="i">
              <template #label>
                <span :title="param.description">{{ param.label }}</span>
              </template>
              <el-select
                v-if="['SELECT', 'MULTI_SELECT'].indexOf(param.type) > -1"
                :id="`opt_${param.name}`"
                v-model="param.value"
                :class="param.unit ? 'with-unit' : ''"
                :multiple="param.type === 'MULTI_SELECT'"
                :placeholder="param.placeholder"
                collapse-tags
              >
                <el-option
                  v-for="(item, i) in param.options"
                  :key="i"
                  :label="item"
                  :value="param.optionsVal[i] || item"
                />
              </el-select>
              <el-input
                v-else
                :id="`txt_${param.name}`"
                v-model="param.value"
                :class="param.unit ? 'with-unit' : ''"
                :type="param.type.toLowerCase()"
                :placeholder="param.placeholder"
              />
              <span v-if="param.unit" class="ml-3"> {{ param.unit }}</span>
            </el-form-item>
          </div>
          <div v-show="activeIndex === '3'">
            <el-form-item :label="t('strategyExplorer.testContracts')">
              <ContractSelection
                id="optContracts"
                v-model="form.contracts"
                channelType="PLAYBACK"
                :multiple="true"
              />
            </el-form-item>
          </div>
        </el-form>
      </el-main>
    </el-container>

    <template v-slot:footer>
      <div class="dialog-footer">
        <el-button id="btnClose" @click="handleClose">{{ t("action.cancel") }}</el-button>
        <el-button id="btnSave" type="primary" @click="handleSave">{{
          t("action.save")
        }}</el-button>
      </div>
    </template>
  </el-dialog>
</template>
<style>
.module-dialog {
  width: 600px !important;
}

.module-dialog.mobile {
  width: 100% !important;
}
</style>
<style lang="scss" scoped>
.module-dialog {
  .el-aside {
    width: 160px;
  }

  .el-menu {
    height: 100%;
  }

  .with-unit {
    width: 140px;
  }
}

.module-dialog.mobile {
  .el-aside {
    width: 60px;
  }

  .el-main {
    min-height: calc(100vh - 130px);
    max-height: calc(100vh - 130px);
  }
}
</style>
