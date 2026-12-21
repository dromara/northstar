<script setup lang="ts">
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { deviceDetection } from "@pureadmin/utils";

const tradePanelStore = useTradePanelStoreHook();
const isMobile = deviceDetection();
</script>

<template>
  <div
    class="flex flex-col"
    :style="{ height: `calc(100vh - 82px - ${tradePanelStore.panelHeight}px)` }"
  >
    <div class="w-full flex justify-between" :class="isMobile ? 'mb-3' : ''">
      <slot name="header" />
    </div>
    <div class="overflow-hidden flex-1">
      <slot />
    </div>
    <slot name="popups" />
  </div>
</template>
