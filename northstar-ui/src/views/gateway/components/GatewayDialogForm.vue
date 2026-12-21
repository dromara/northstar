<script setup lang="ts">
import ContractSelection from "@/components/ContractSelection/index.vue";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { rawObject } from "@/utils/helper";
import { message } from "@/utils/message";
import { deviceDetection } from "@pureadmin/utils";
import { FormInstance } from "element-plus";
import type { GatewayDescription } from "types/northstar";
import { PropType, computed, nextTick, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import GatewaySettingsDialogForm from "./GatewaySettingsDialogForm.vue";

const gatewayStore = useGatewayStoreHook();
const metadataStore = useMetadataStoreHook();

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  mode: {
    type: String,
    default: "NEW"
  },
  data: {
    type: Object as PropType<GatewayDescription>,
    default: () => ({})
  }
});

const isMobile = deviceDetection();
const ruleFormRef = ref<FormInstance>();
const settingsVisible = ref(false);
const formVisible = ref(false);
const formData = ref<GatewayDescription>(props.data);
const subscribedContracts = ref([]);
const { t, locale } = useI18n();
const contractOptions = ref([]);
const submitForm = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  formData.value.subscribedContracts = subscribedContracts.value
    ? [...subscribedContracts.value]
    : [];
  metadataStore.gatewaySettings[formData.value.channelType]?.forEach(item => {
    if (item.required && (!formData.value.settings || !formData.value.settings[item.name])) {
      const errMsg = t("message.fieldIsRequired", { field: item.label });
      message(errMsg, { type: "error" });
      throw new Error(errMsg);
    }
  });
  if (!formData.value.settings) {
    formData.value.settings = {};
  }
  await formEl.validate(valid => {
    if (valid) {
      message(t("message.submitted"), { type: "success" });
      const gd: GatewayDescription = rawObject(formData.value);
      if (props.mode === "NEW") {
        gatewayStore.addGateway(gd);
      } else {
        gatewayStore.updateGateway(gd);
      }
      formVisible.value = false;
      nextTick(() => resetForm(formEl));
    }
  });
};

const openSettings = () => {
  settingsVisible.value = true;
};

const resetForm = (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  formEl.resetFields();
  subscribedContracts.value = [];
};

const closeDialog = () => {
  formVisible.value = false;
  nextTick(() => resetForm(ruleFormRef.value));
};

const emit = defineEmits(["update:visible"]);
watch(
  () => formVisible.value,
  val => {
    emit("update:visible", val);
  }
);

watch(
  () => props.data,
  val => {
    formData.value = val;
    if (props.mode !== "NEW") {
      subscribedContracts.value = formData.value.subscribedContracts || [];
      contractOptions.value = subscribedContracts.value;
    }
  }
);

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
  }
);

watch(
  () => formData.value.channelType,
  () => {
    if (props.mode === "NEW") {
      subscribedContracts.value = [];
    }
    if (formData.value.gatewayUsage === "MARKET_DATA") {
      formData.value.gatewayId = formData.value.channelType;
      if (props.mode === "NEW") {
        formData.value.autoConnect = formData.value.channelType !== "PLAYBACK";
      }
    }
  }
);

watch(
  () => formData.value.gatewayUsage,
  val => {
    if (val === "MARKET_DATA") {
      formData.value.gatewayId = formData.value.channelType;
    }
  }
);

const title = computed(() => {
  return {
    NEW: t("gateway.title.create"),
    EDIT: t("gateway.title.update"),
    VIEW: t("gateway.title.view")
  }[props.mode];
});

const mktGatewayIds = computed(() => {
  return gatewayStore.gatewayList
    .filter(item => item.description.gatewayUsage === "MARKET_DATA")
    .map(item => item.description.gatewayId);
});

const hasNoField = computed(() => {
  const fields = metadataStore.gatewaySettings[formData.value.channelType];
  if (!fields) return true;
  return !Object.keys(fields).length;
});
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="title"
    :width="680"
    draggable
    :fullscreen="isMobile"
    :close-on-click-modal="false"
    :before-close="closeDialog"
  >
    <!-- 表单内容 -->
    <el-form
      ref="ruleFormRef"
      :model="formData"
      :inline="true"
      label-width="100px"
      :disabled="props.mode === 'VIEW'"
    >
      <el-form-item :label="t('gateway.ID')" prop="gatewayId" required>
        <el-input
          id="txtId"
          v-model="formData.gatewayId"
          :style="isMobile ? { width: '200px' } : { width: '160px' }"
          :disabled="formData.gatewayUsage === 'MARKET_DATA' || props.mode === 'EDIT'"
        />
      </el-form-item>
      <el-form-item :label="t('gateway.description')" prop="description">
        <el-input
          v-model="formData.description"
          :style="isMobile ? { width: '200px' } : { width: '220px' }"
        />
      </el-form-item>
      <el-form-item :label="t('gateway.usage')" prop="gatewayUsage" required>
        <el-select
          id="optGatewayUsage"
          v-model="formData.gatewayUsage"
          :style="isMobile ? { width: '200px' } : { width: '160px' }"
          :disabled="props.mode !== 'NEW'"
        >
          <el-option :label="t('gateway.usageMarketData')" value="MARKET_DATA" />
          <el-option :label="t('gateway.usageTrade')" value="TRADE" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('gateway.connection')" prop="autoConnect">
        <el-switch
          v-model="formData.autoConnect"
          :disabled="formData.channelType === 'PLAYBACK'"
          :active-text="t('gateway.autoConnection')"
        />
      </el-form-item>
      <el-form-item :label="t('gateway.channel')" prop="channelType" required>
        <el-select
          v-if="formData.gatewayUsage === 'MARKET_DATA'"
          id="optChannel"
          v-model="formData.channelType"
          :style="isMobile ? { width: '200px' } : { width: '160px' }"
          :disabled="props.mode !== 'NEW'"
        >
          <el-option
            v-for="(item, i) in metadataStore.marketChannels"
            :key="i"
            :label="item"
            :value="item"
          />
        </el-select>
        <el-select
          v-else
          id="optChannel"
          v-model="formData.channelType"
          :style="isMobile ? { width: '200px' } : { width: '160px' }"
          :disabled="props.mode !== 'NEW'"
        >
          <el-option
            v-for="(item, i) in metadataStore.accountChannels"
            :key="i"
            :label="item"
            :value="item"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-if="formData.gatewayUsage === 'TRADE'"
        :label="t('gateway.bindedMarketGateway')"
        prop="bindedMktGatewayId"
        required
        value-key="name"
      >
        <el-select
          id="optMktGateway"
          v-model="formData.bindedMktGatewayId"
          :style="isMobile ? { width: '200px' } : { width: '220px' }"
        >
          <el-option v-for="(item, i) in mktGatewayIds" :key="i" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="formData.gatewayUsage === 'MARKET_DATA'" :label="t('gateway.contracts')">
        <ContractSelection
          id="optSubscribedContracts"
          v-model="subscribedContracts"
          :channel-type="formData.channelType"
          :style="isMobile ? { width: '200px' } : { width: '220px' }"
          multiple
        />
      </el-form-item>
      <el-form-item
        v-if="formData.gatewayUsage === 'MARKET_DATA'"
        :label="t('gateway.subscribedContracts')"
      >
        <el-tag v-if="!subscribedContracts?.length" type="info">
          {{ t("gateway.noneContract") }}
        </el-tag>
        <el-tag
          v-for="(c, i) in subscribedContracts"
          :key="i"
          type="warning"
          class="mr-1 mb-1"
          :title="`${t('priceboard.symbol')}: ${c.symbol}`"
        >
          {{ locale === "zh" ? c.name : c.symbol }}
        </el-tag>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="closeDialog">{{ t("action.cancel") }}</el-button>
      <el-button id="btnGatewaySettings" :disabled="hasNoField" @click="openSettings">
        {{ t("gateway.settings") }}
      </el-button>
      <el-button
        v-if="props.mode !== 'VIEW'"
        id="btnSaveGateway"
        type="primary"
        @click="submitForm(ruleFormRef)"
      >
        {{ t("action.confirm") }}
      </el-button>
    </template>
    <GatewaySettingsDialogForm
      v-model:visible="settingsVisible"
      :channal-type="formData.channelType"
      :data="formData.settings"
      @on-save="obj => (formData.settings = obj)"
    />
  </el-dialog>
</template>
