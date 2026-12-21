<script setup lang="ts">
import gatewayApi from "@/api/gateway";
import MoneyIcon from "@/assets/svg/money.svg?component";
import { useAppStoreHook } from "@/store/modules/app";
import { FormInstance } from "element-plus";
import type { GatewayVO } from "types/northstar";
import { computed, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const appStore = useAppStoreHook();

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  gateway: {
    type: Object as PropType<GatewayVO>,
    default: () => ({})
  }
});
const emit = defineEmits(["update:visible"]);
const ruleFormRef = ref<FormInstance>();
const formVisible = ref(false);
const moneyIO = ref(100000);
const balance = ref(0);
const { t } = useI18n();
const submitForm = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  gatewayApi.deposit(props.gateway, moneyIO.value).then(val => {
    balance.value = val;
  });
};

const closeDialog = () => {
  emit("update:visible", false);
};

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
    gatewayApi.deposit(props.gateway, 0).then(val => {
      balance.value = val;
    });
    moneyIO.value = 100000;
  }
);

const gatewayName = computed(() => {
  return (props.gateway as GatewayVO).description.gatewayId;
});
</script>
<template>
  <el-dialog
    id="popMoneyIO"
    v-model="formVisible"
    :title="t('gateway.deposit.title')"
    :width="280"
    draggable
    :fullscreen="appStore.getDevice === 'mobile'"
    :before-close="closeDialog"
  >
    <!-- 表单内容 -->
    <div id="simBalance" class="w-full px-[40px]">
      <el-statistic
        :title="t('gateway.deposit.account', { name: gatewayName })"
        :value="balance || 0"
      >
        <template #prefix>
          <MoneyIcon />
        </template>
      </el-statistic>
    </div>
    <template #footer>
      <el-form ref="ruleFormRef" :inline="true" label-width="100px">
        <el-input-number
          v-model="moneyIO"
          :step="100000"
          :style="appStore.getDevice === 'mobile' ? { width: '200px' } : { width: '140px' }"
        />
        <el-button id="btnSaveDeposit" class="ml-3" @click="submitForm(ruleFormRef)">
          OK
        </el-button>
      </el-form>
    </template>
  </el-dialog>
</template>
