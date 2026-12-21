<script setup lang="ts">
import rlApi from "@/api/rl";
import { message } from "@/utils/message";
import { hyperPrecisionOf } from "@/views/rl/training/hyperParams";
import type { ComponentField } from "types/northstar";
import type { RLHyperParams } from "types/rl";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  taskId: {
    type: String,
    default: ""
  },
  modelId: {
    type: String,
    default: ""
  },
  params: {
    type: Object as () => RLHyperParams,
    default: () => ({})
  }
});

const emit = defineEmits(["update:visible", "saved"]);

const { t } = useI18n();
const formVisible = ref(false);
const submitting = ref(false);
const form = ref<RLHyperParams>({ ...props.params });
const hyperParamFields = ref<ComponentField[]>([]);

// 超参数字段清单由模型的 Hyperparameter 定义决定，通过接口获取
const sortedFields = computed(() =>
  [...hyperParamFields.value].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
);

const closeDialog = () => {
  formVisible.value = false;
};

const submitForm = () => {
  submitting.value = true;
  rlApi
    .updateParams(props.taskId, { ...form.value })
    .then(() => {
      message(t("rl.updateSuccess"), { type: "success" });
      emit("saved");
      closeDialog();
    })
    .finally(() => {
      submitting.value = false;
    });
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
    if (val) {
      form.value = { ...props.params };
      rlApi.findModels().then(models => {
        hyperParamFields.value =
          models.find(item => item.modelId === props.modelId)?.hyperParamFields || [];
      });
    }
  }
);
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="t('rl.title.adjustParams')"
    :width="480"
    draggable
    :before-close="closeDialog"
  >
    <el-alert
      class="mb-4"
      type="info"
      :closable="false"
      :title="t('rl.hyperParams.nextRoundEffective')"
    />
    <el-form :model="form" label-width="260px">
      <el-form-item v-for="item in sortedFields" :key="item.name">
        <template #label>
          <span :title="item.description">{{ item.label }}</span>
        </template>
        <el-input-number
          v-model="form[item.name]"
          :min="item.min"
          :max="item.max"
          :precision="hyperPrecisionOf(item.type, form[item.name])"
          :step="item.type === 'INTEGER' ? 1 : 0.0001"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="closeDialog">{{ t("action.cancel") }}</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">
        {{ t("action.confirm") }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped lang="scss">
// 中英 label 均不允许换行
:deep(.el-form-item__label) {
  white-space: nowrap;
}
</style>
