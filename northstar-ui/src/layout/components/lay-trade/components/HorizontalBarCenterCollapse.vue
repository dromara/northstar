<script setup lang="ts">
import { useNav } from "@/layout/hooks/useNav";
import { useGlobal } from "@pureadmin/utils";
import { computed } from "vue";
import { useI18n } from "vue-i18n";

import ArrowUp from "@iconify-icons/ri/arrow-up-double-fill";

interface Props {
  isActive: boolean;
}

withDefaults(defineProps<Props>(), {
  isActive: false
});

const { t } = useI18n();
const { tooltipEffect } = useNav();

const iconClass = computed(() => {
  return ["w-[16px]", "h-[16px]"];
});

const { $storage } = useGlobal<GlobalPropertiesApi>();
const themeColor = computed(() => $storage.layout?.themeColor);

const emit = defineEmits<{
  (e: "toggleClick"): void;
}>();

const toggleClick = () => {
  emit("toggleClick");
};
</script>

<template>
  <div
    id="btnToggleTradePanel"
    v-tippy="{
      content: isActive ? t('tradePanel.close') : t('tradePanel.open'),
      theme: tooltipEffect,
      hideOnClick: 'toggle',
      placement: 'auto'
    }"
    class="center-collapse"
    @click="toggleClick"
  >
    <IconifyIconOffline
      :icon="ArrowUp"
      :class="[iconClass, themeColor === 'light' ? '' : 'text-primary']"
      :style="{ transform: !isActive ? 'none' : 'rotateX(180deg)' }"
    />
  </div>
</template>
<style lang="scss" scoped>
.center-collapse {
  position: absolute;
  right: 2px;
  left: 50%;
  z-index: 1002;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 24px;
  cursor: pointer;
  background: var(--el-bg-color);
  border: 1px solid var(--pure-border-color);
  border-radius: 4px;
  transform: translate(12px, -50%);
}
</style>
