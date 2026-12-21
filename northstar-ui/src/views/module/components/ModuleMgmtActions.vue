<script setup lang="ts">
import moduleApi from "@/api/module";
import More2Fill from "@iconify-icons/ri/more-2-fill";
import { ElInput, ElMessageBox } from "element-plus";
import { ModuleVO } from "types/northstar";
import { computed, h, ref } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  item: {
    type: Object as PropType<ModuleVO>,
    default: null
  },
  batchMode: {
    type: Boolean,
    default: false
  }
});

const { t } = useI18n();
const emit = defineEmits([
  "click-enable",
  "click-disable",
  "click-reset",
  "click-copy",
  "click-edit",
  "click-remove",
  "click-runtime",
  "click-logging"
]);

const isActive = computed(() => {
  return (props.item as ModuleVO).enabled;
});

const isPlaybackModule = computed(() => {
  return (props.item as ModuleVO).description.usage === "PLAYBACK";
});

const isNormal = computed(() => {
  return (props.item as ModuleVO).state !== "ERROR";
});
</script>

<template>
  <el-dropdown id="btnAct" trigger="click">
    <IconifyIconOffline :icon="More2Fill" class="text-[24px]" />
    <template #dropdown>
      <el-dropdown-menu>
        <el-dropdown-item
          v-if="!isActive && isNormal"
          id="btnEnableModule"
          @click="() => emit('click-enable')"
        >
          {{ t("action.enable") }}
        </el-dropdown-item>
        <el-dropdown-item
          v-if="isActive && isNormal"
          id="btnDisableModule"
          @click="() => emit('click-disable')"
        >
          {{ t("action.disable") }}
        </el-dropdown-item>
        <el-dropdown-item
          v-if="!isActive && isNormal && !batchMode"
          id="btnUpdateModule"
          @click="() => emit('click-edit')"
        >
          {{ t("action.edit") }}
        </el-dropdown-item>
        <el-dropdown-item
          v-if="isNormal && !batchMode"
          id="btnCopyModule"
          @click="() => emit('click-copy')"
        >
          {{ t("action.copy") }}
        </el-dropdown-item>
        <el-dropdown-item
          v-if="isNormal && !batchMode"
          id="btnRuntime"
          @click="() => emit('click-runtime')"
        >
          {{ t("action.runtime") }}
        </el-dropdown-item>
        <el-dropdown-item v-if="!batchMode" id="btnLogging" @click="() => emit('click-logging')">
          {{ t("action.logging") }}
        </el-dropdown-item>
        <el-dropdown-item
          v-if="isNormal && !batchMode"
          id="btnResetModule"
          @click="() => emit('click-reset')"
        >
          {{ t("action.reset") }}
        </el-dropdown-item>

        <el-dropdown-item
          v-if="!isActive && !batchMode"
          id="btnRemoveModule"
          @click="() => emit('click-remove')"
        >
          {{ t("action.remove") }}
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>
