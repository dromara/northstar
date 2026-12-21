<script setup lang="ts">
import metadataApi from "@/api/metadata";
import AgentIcon from "@/assets/svg/automation.svg?component";
import ContractIcon from "@/assets/svg/contract.svg?component";
import AccountIcon from "@/assets/svg/exchange.svg?component";
import InfoIcon from "@/assets/svg/info.svg?component";
import SettingsIcon from "@/assets/svg/settings.svg?component";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { useModuleStoreHook } from "@/store/modules/module";
import { rawObject } from "@/utils/helper";
import { message } from "@/utils/message";
import { deviceDetection } from "@pureadmin/utils";
import {
  ContractSimpleInfo,
  GatewayVO,
  ModuleDescription,
  ModuleVO,
  StrategyMetaInfo
} from "types/northstar";
import { computed, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import moduleApi from "@/api/module";
import { ElLoading } from "element-plus";

const props = defineProps({
  mode: {
    type: String,
    default: "new"
  },
  visible: {
    type: Boolean,
    default: false
  },
  data: {
    type: Object as PropType<ModuleDescription>,
    default: () => null
  }
});
const emit = defineEmits(["update:visible"]);
const periodsOpt = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d"];
const { t, locale } = useI18n();
const moduleStore = useModuleStoreHook();
const metadataStore = useMetadataStoreHook();
const gatewayStore = useGatewayStoreHook();
const showDemoStrategy = ref(false);
const isVisible = ref(props.visible);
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

const activeIndex = ref("1");

const defaultSettings = {
  name: "",
  type: "SPECULATION",
  usage: "UAT",
  weeksOfDataForPreparation: 0,
  moduleCacheDataSize: 500,
  closingPolicy: "FIRST_IN_FIRST_OUT",
  initBalance: 10000,
  defaultVolume: 1,
  orderPlusTick: 0,
  bindedAccounts: [],
  bindedContracts: [],
  strategySetting: null
};

const form = ref<ModuleDescription>(Object.assign({}, defaultSettings));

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

watch(
  () => form.value.usage,
  val => {
    if (val === "PLAYBACK") {
      form.value.weeksOfDataForPreparation = 0;
    }
  }
);

const readOnly = computed(() => {
  return props.mode === "view";
});

const isMobile = deviceDetection();

const tradeStrategyOptions = computed((): StrategyMetaInfo[] => {
  return metadataStore.strategySettings.filter(
    item => !item.name.includes("示例") || showDemoStrategy.value
  );
});

const filtedContracts = ref<ContractSimpleInfo[]>([]);

const accountOptions = computed(() => {
  return gatewayStore.gatewayList.filter(
    (item: GatewayVO) => item.description.gatewayUsage === "TRADE"
  );
});

const loading = ref(false);
const searchBy = (query: string) => {
  loading.value = true;
  metadataApi
    .subContractsOfAccounts(form.value.bindedAccounts, query)
    .then((items: ContractSimpleInfo[]) => {
      loading.value = false;
      filtedContracts.value = items;
    });
};

const visibleContracts = computed((): ContractSimpleInfo[] => {
  const partial = filtedContracts.value.slice(0, 50);
  if (form.value.bindedContracts?.length) {
    const filterMap = new Map();
    partial.forEach(item => filterMap.set(item.id, item));
    form.value.bindedContracts.forEach((item: ContractSimpleInfo) => filterMap.set(item.id, item));
    return [...filterMap.values()];
  }
  return partial;
});

const title = computed(() => {
  return {
    new: t("module.title.create"),
    edit: t("module.title.update")
  }[props.mode];
});

const onChangeTab = val => {
  activeIndex.value = val;
};
const handleClose = () => {
  form.value = Object.assign({}, defaultSettings);
  isVisible.value = false;
  emit("update:visible", false);
};

const validateSettings = () => {
  let flag = true;
  if (!form.value.name || !form.value.name.trim()) {
    message(t("message.moduleNameShouldNotBeEmpty"), { type: "error" });
    flag = false;
  }
  if (!form.value.strategySetting) {
    message(t("message.moduleStrategyNotEmpty"), { type: "error" });
    flag = false;
  }
  if (!form.value.bindedAccounts.length) {
    message(t("message.moduleAccountNotEmpty"), { type: "error" });
    flag = false;
  }
  if (!form.value.bindedContracts.length) {
    message(t("message.moduleContractsNotEmpty"), { type: "error" });
    flag = false;
  }
  return flag;
};

const createModule = async () => {
  if (!validateSettings()) {
    throw new Error();
  }
  const md: ModuleDescription = form.value;
  if (moduleStore.moduleList.find((m: ModuleVO) => m.description.name === md.name)) {
    message(t("message.duplicatedModule", { name: md.name }), { type: "error" });
    throw new Error(t("message.duplicatedModule", { name: md.name }));
  }
  const loading = ElLoading.service({
    lock: true,
    text: "Loading",
    background: "rgba(0, 0, 0, 0.7)"
  });
  try {
    await moduleApi.create(md);
  } finally {
    loading.close();
  }
  handleClose();
};

const updateModule = async () => {
  if (!validateSettings()) {
    throw new Error();
  }
  const loading = ElLoading.service({
    lock: true,
    text: "Loading",
    background: "rgba(0, 0, 0, 0.7)"
  });
  try {
    await moduleApi.update(form.value, false);
  } finally {
    loading.close();
  }
  handleClose();
};

const saveSettingAndMore = async () => {
  if (!validateSettings()) {
    throw new Error();
  }
  const md: ModuleDescription = form.value;
  if (moduleStore.moduleList.find((m: ModuleVO) => m.description.name === md.name)) {
    message(t("message.duplicatedModule", { name: md.name }), { type: "error" });
    throw new Error(t("message.duplicatedModule", { name: md.name }));
  }
  const loading = ElLoading.service({
    lock: true,
    text: "Loading",
    background: "rgba(0, 0, 0, 0.7)"
  });
  try {
    await moduleApi.create(rawObject(md));
  } finally {
    loading.close();
  }
  form.value.name = "";
};
</script>

<template>
  <el-dialog
    id="popModuleForm"
    v-model="isVisible"
    :title="title"
    :width="`${isMobile ? '100%' : '50%'}`"
    :class="['module-dialog', `${isMobile ? 'mobile' : ''}`]"
    :fullscreen="isMobile"
    :close-on-click-modal="readOnly"
    @close="handleClose"
  >
    <el-container>
      <el-aside>
        <el-menu :default-active="activeIndex" @select="onChangeTab">
          <el-menu-item id="tabInfo" index="1">
            <SettingsIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{ t("module.form.settings") }}</span>
            </template>
          </el-menu-item>
          <el-menu-item id="tabStrategy" index="2">
            <AgentIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{ t("module.form.strategy") }}</span>
            </template>
          </el-menu-item>
          <el-menu-item id="tabAccounts" index="3">
            <AccountIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{
                t("module.form.accountsAndContracts")
              }}</span>
            </template>
          </el-menu-item>
          <el-menu-item index="4">
            <ContractIcon width="24" height="24" />
            <template v-slot:title>
              <span v-if="!isMobile" class="indent-2">{{ t("module.form.symbols") }}</span>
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
            <el-form-item prop="name" :label="t('module.name')">
              <el-input
                id="txtName"
                v-model="form.name"
                :maxlength="16"
                :disabled="props.mode !== 'new'"
              />
            </el-form-item>
            <el-form-item prop="initBalance" :label="t('module.amount')">
              <el-input
                id="txtInitBalance"
                v-model="form.initBalance"
                type="number"
                :disabled="readOnly"
              />
            </el-form-item>
            <el-form-item prop="type" :label="t('module.type')">
              <el-select id="optType" v-model="form.type" data-cy="optType" :disabled="readOnly">
                <el-option :label="t('module.typeVal.spec')" value="SPECULATION" />
                <el-option :label="t('module.typeVal.arbit')" value="ARBITRAGE" />
              </el-select>
            </el-form-item>
            <el-form-item prop="usage" :label="t('module.usage')">
              <el-select id="optUsage" v-model="form.usage" data-cy="optUsage" :disabled="readOnly">
                <el-option :label="t('module.usageVal.playback')" value="PLAYBACK" />
                <el-option :label="t('module.usageVal.uat')" value="UAT" />
                <el-option :label="t('module.usageVal.prod')" value="PROD" />
              </el-select>
            </el-form-item>
            <el-form-item prop="closingPolicy" :label="t('module.closingPolicy')">
              <el-select
                id="optClosingPolicy"
                v-model="form.closingPolicy"
                data-cy="optClosingPolicy"
                :disabled="readOnly"
              >
                <el-option :label="t('module.closingPolicyVal.FIFO')" value="FIRST_IN_FIRST_OUT" />
                <el-option :label="t('module.closingPolicyVal.FILO')" value="FIRST_IN_LAST_OUT" />
                <el-option
                  :label="t('module.closingPolicyVal.CPHT')"
                  value="CLOSE_PASSED_HEGDE_TODAY"
                  :disabled="form.usage !== 'PROD'"
                />
              </el-select>
            </el-form-item>
            <el-form-item prop="weeksOfDataForPreparation" :label="t('module.preloadDataset')">
              <el-input-number
                id="txtPreloadWeeks"
                v-model="form.weeksOfDataForPreparation"
                :min="0"
              />
              <span class="ml-3">{{ `${t("module.unit.week")}` }}</span>
            </el-form-item>
            <el-form-item prop="moduleCacheDataSize" :label="t('module.cacheDataset')">
              <el-input-number
                id="txtCacheSize"
                v-model="form.moduleCacheDataSize"
                :disabled="readOnly"
                :min="100"
              />
              <span class="ml-3">{{ `${t("module.unit.bar")}` }}</span>
            </el-form-item>
            <el-form-item prop="defaultVolume" :title="t('module.defaultVolDetail')">
              <template #label>
                <span>{{ `${t("module.defaultVol")}` }}</span>
                <InfoIcon width="20" height="20" />
              </template>
              <el-input-number
                id="txtDefaultVol"
                v-model="form.defaultVolume"
                :disabled="readOnly"
                :min="1"
              />
              <span class="ml-3">{{ `${t("module.unit.tradeUnit")}` }}</span>
            </el-form-item>
            <el-form-item prop="orderPlusTick" :title="t('module.exceedingTickDetail')">
              <template #label>
                <span>{{ `${t("module.exceedingTick")}` }}</span>
                <InfoIcon width="20" height="20" />
              </template>
              <el-input-number v-model="form.orderPlusTick" :disabled="readOnly" :min="0" />
              <span class="ml-3">{{ `${t("module.unit.tick")}` }}</span>
            </el-form-item>
          </div>
          <div v-show="activeIndex === '2'">
            <div class="p-2">
              <el-checkbox
                id="boxShowDemo"
                v-model="showDemoStrategy"
                :disabled="props.mode === 'edit'"
                >{{ t("module.showDemoStrategy") }}</el-checkbox
              >
            </div>
            <el-form-item :label="t('module.bindStrategy')">
              <el-select
                id="optStrategy"
                v-model="form.strategySetting"
                :disabled="props.mode !== 'new'"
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
                :disabled="readOnly"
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
                :disabled="readOnly"
              />
              <span v-if="param.unit" class="ml-3"> {{ param.unit }}</span>
            </el-form-item>
          </div>
          <div v-show="activeIndex === '3'">
            <el-form-item :label="t('module.bindAccount')">
              <el-select
                id="optAccounts"
                v-model="form.bindedAccounts"
                data-cy="optAccounts"
                multiple
                :disabled="readOnly"
                value-key="description.gatewayId"
              >
                <el-option
                  v-for="(acc, i) in accountOptions"
                  :key="i"
                  :label="acc.description.gatewayId"
                  :value="acc.description.gatewayId"
                />
              </el-select>
            </el-form-item>
            <el-form-item :label="t('module.bindContract')">
              <el-select
                id="optContracts"
                v-model="form.bindedContracts"
                data-cy="optContracts"
                multiple
                remote
                :remote-method="searchBy"
                remote-show-suffix
                filterable
                clearable
                :loading="loading"
                value-key="id"
              >
                <el-option
                  v-for="(item, i) in visibleContracts"
                  :key="i"
                  :value="item"
                  :label="locale === 'zh' ? item.name : item.symbol"
                />
                <template
                  v-if="
                    visibleContracts.length > 0 && visibleContracts.length < filtedContracts.length
                  "
                  #footer
                >
                  <div class="text-center font-bold" style="opacity: 0.9">
                    {{ t("message.tooManyRecords") }}
                  </div>
                </template>
              </el-select>
            </el-form-item>
          </div>
          <div v-show="activeIndex === '4'">
            <el-table :data="form.bindedContracts" style="width: 100%">
              <el-table-column
                :prop="locale === 'zh' ? 'name' : 'symbol'"
                :label="t('module.contract.name')"
                align="center"
                width="100px"
              />
              <el-table-column
                prop="unifiedSymbol"
                :label="t('module.contract.symbol')"
                align="center"
              >
                <template v-slot="scope">
                  <span style="user-select: all">{{ scope.row.unifiedSymbol }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-form>
      </el-main>
    </el-container>

    <template v-slot:footer>
      <div class="dialog-footer">
        <el-button id="btnClose" @click="handleClose">{{ t("action.cancel") }}</el-button>
        <el-button
          v-if="props.mode === 'edit'"
          id="btnUpdateModule"
          type="primary"
          @click="updateModule"
          >{{ t("action.save") }}</el-button
        >
        <el-button
          v-if="props.mode === 'new'"
          id="btnSaveModule"
          type="primary"
          @click="createModule"
          >{{ t("action.save") }}</el-button
        >
        <el-button v-if="props.mode === 'new'" type="primary" @click="saveSettingAndMore"
          >{{ t("action.save") }} | {{ t("action.continue") }}</el-button
        >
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
