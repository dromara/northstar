<script setup lang="ts">
import { useAppStoreHook } from "@/store/modules/app";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { rawObject } from "@/utils/helper";
import { message } from "@/utils/message";
import { FormInstance } from "element-plus";
import moment from "moment";
import { ComponentField } from "types/northstar";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  channalType: {
    type: String,
    default: ""
  },
  data: {
    type: Object,
    default: () => ({})
  }
});
const appStore = useAppStoreHook();
const metadataStore = useMetadataStoreHook();
const ruleFormRef = ref<FormInstance>();
const gatewaySettings = ref(props.data);
const formVisible = ref(false);
const { t } = useI18n();

const emit = defineEmits(["update:visible", "on-save"]);
const submitForm = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  metadataStore.gatewaySettings[props.channalType].forEach(item => {
    if (!gatewaySettings.value[item.name] && item.required) {
      const errMsg = t("message.fieldIsRequired", { field: item.label });
      message(errMsg, { type: "error" });
      throw new Error(errMsg);
    }
  });
  emit("on-save", rawObject(gatewaySettings.value));
  closeDialog();
};

const resetForm = (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  formEl.resetFields();
};

const closeDialog = () => {
  formVisible.value = false;
  resetForm(ruleFormRef.value);
};

watch(
  () => formVisible.value,
  val => {
    emit("update:visible", val);
  }
);

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
  }
);

watch(
  () => props.data,
  val => {
    gatewaySettings.value = val;
  }
);

const fieldComponents = computed(() => {
  const components: Array<ComponentField> = metadataStore.gatewaySettings[props.channalType];
  if (components && components.length) {
    return components.sort((a, b) => (a.order < b.order ? -1 : 1));
  }
  return components;
});

const last1week = () => {
  gatewaySettings.value["preStartDate"] = moment().subtract(37, "days").format("YYYYMMDD");
  gatewaySettings.value["startDate"] = moment().subtract(7, "days").format("YYYYMMDD");
  gatewaySettings.value["endDate"] = moment().format("YYYYMMDD");
};

const last3month = () => {
  gatewaySettings.value["preStartDate"] = moment().subtract(5, "months").format("YYYYMMDD");
  gatewaySettings.value["startDate"] = moment().subtract(3, "months").format("YYYYMMDD");
  gatewaySettings.value["endDate"] = moment().format("YYYYMMDD");
};

const last1year = () => {
  gatewaySettings.value["preStartDate"] = moment().subtract(14, "months").format("YYYYMMDD");
  gatewaySettings.value["startDate"] = moment().subtract(12, "months").format("YYYYMMDD");
  gatewaySettings.value["endDate"] = moment().format("YYYYMMDD");
};

const last2year = () => {
  gatewaySettings.value["preStartDate"] = moment().subtract(26, "months").format("YYYYMMDD");
  gatewaySettings.value["startDate"] = moment().subtract(24, "months").format("YYYYMMDD");
  gatewaySettings.value["endDate"] = moment().format("YYYYMMDD");
};
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="t('gateway.settings')"
    :width="420"
    draggable
    :fullscreen="appStore.getDevice === 'mobile'"
    :before-close="closeDialog"
  >
    <!-- 表单内容 -->
    <el-form ref="ruleFormRef" :model="gatewaySettings" label-width="100px" width="200px">
      <div v-if="channalType === 'PLAYBACK'" class="flex flex-row justify-center mb-4">
        <el-button @click="last1week">近一周</el-button>
        <el-button @click="last3month">近三月</el-button>
        <el-button @click="last1year">近一年</el-button>
        <el-button @click="last2year">近两年</el-button>
      </div>
      <el-form-item v-for="(item, i) in fieldComponents" :key="i" :required="item.required">
        <template #label>
          <span :title="item.description">{{ item.label }}</span>
        </template>
        <el-input
          v-if="['TEXT', 'PASSWORD', 'NUMBER'].indexOf(item.type) > -1"
          :id="item.name"
          v-model="gatewaySettings[item.name]"
          :type="item.type === 'NUMBER' ? 'number' : 'text'"
          :show-password="item.type === 'PASSWORD'"
          :placeholder="item.placeholder || undefined"
          autocomplete="off"
        />
        <el-date-picker
          v-if="item.type === 'DATE'"
          :id="item.name"
          v-model="gatewaySettings[item.name]"
          type="date"
          :disabled-date="
            date => channalType === 'PLAYBACK' && moment(date).isBefore(moment('2021-01-01'))
          "
          :placeholder="item.placeholder || t('message.pickDate')"
          value-format="YYYYMMDD"
        />
        <el-select
          v-if="['SELECT', 'MULTI_SELECT'].indexOf(item.type) > -1"
          :id="item.name"
          v-model="gatewaySettings[item.name]"
          :multiple="item.type === 'MULTI_SELECT'"
          :placeholder="item.placeholder || undefined"
          collapse-tags
        >
          <el-option
            v-for="(val, i) in item.optionsVal"
            :key="i"
            :label="item.options[i]"
            :value="val"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="closeDialog">{{ t("action.cancel") }}</el-button>
      <el-button id="btnSaveGatewaySettings" type="primary" @click="submitForm(ruleFormRef)">
        {{ t("action.confirm") }}
      </el-button>
    </template>
  </el-dialog>
</template>
