<script setup lang="ts">
import FastForwardIcon from "@/assets/svg/btn_fast_forward.svg?component";
import PauseIcon from "@/assets/svg/btn_pause.svg?component";
import PlayIcon from "@/assets/svg/btn_play.svg?component";
import ReloadIcon from "@/assets/svg/btn_reload.svg?component";
import PlayNextIcon from "@/assets/svg/btn_play_next.svg?component";
import { useAppStoreHook } from "@/store/modules/app";
import { usePlaybackStoreHook } from "@/store/modules/playback";
import type { GatewayVO } from "types/northstar";
import { computed, onMounted, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useMagicKeys, whenever } from "@vueuse/core";

const appStore = useAppStoreHook();
const playbackStore = usePlaybackStoreHook();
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

const emit = defineEmits(["update:visible", "updateRunningTime"]);
const formVisible = ref(false);
const { t } = useI18n();

const closeDialog = () => {
  formVisible.value = false;
  emit("update:visible", false);
};

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
    if (val) {
      playbackStore.refreshStatus();
    }
  }
);

onMounted(() => {
  playbackStore.refreshStatus();
});

const hints = val => {
  return t("gateway.playback.speedBarHints", { n: 500 - linearToNonlinear(val) });
};

const handlePreload = () => {
  playbackStore.preload();
};

const handlePause = () => {
  playbackStore.pause();
};

const handleReset = () => {
  playbackStore.reset();
  emit("updateRunningTime");
};

const handleStart = () => {
  playbackStore.start();
};

const handlePlayNext = () => {
  playbackStore.playByStep();
};

const handleSpeed = () => {
  playbackStore.setPlaySpeed(playbackStore.playSpeed);
};

const displayValue = computed({
  get() {
    return nonlinearToLinear(500 - playbackStore.playSpeed);
  },
  set(y) {
    playbackStore.playSpeed = 500 - linearToNonlinear(y);
  }
});

function linearToNonlinear(x) {
  return Number((500 * (1 - Math.pow(1 - x / 500, 3))).toFixed(0));
}

function nonlinearToLinear(y) {
  return Number((500 * (1 - Math.pow(1 - y / 500, 1 / 3))).toFixed(0));
}

const updateDateTime = () => {
  playbackStore.playingTimestamp = currentDateTime.value.getTime();
  playbackStore.syncTime().then(() => {
    emit("updateRunningTime");
  });
};

const canReset = computed(() => {
  return (
    playbackStore.playbackState !== "PLAYING" &&
    playbackStore.playbackState !== "PRELOADING" &&
    playbackStore.playbackState !== "INITIAL"
  );
});

const canStart = computed(() => {
  return playbackStore.playbackState === "PRELOADED";
});

const canPause = computed(() => {
  return playbackStore.playbackState === "PLAYING";
});

const canPreload = computed(() => {
  return playbackStore.playbackState === "INITIAL";
});

const keys = useMagicKeys();
const btnPreload = ref();
const btnPlay = ref();
const btnPlayNext = ref();
const btnPause = ref();
const btnReset = ref();

whenever(keys["alt_q"], () => {
  if (canPreload.value) {
    console.log("on preload");
    btnPreload.value?.$el.focus();
    btnPreload.value?.$el.click();
  } else if (canStart.value) {
    console.log("on play");
    btnPlay.value?.$el.focus();
    btnPlay.value?.$el.click();
  } else if (canPause.value) {
    console.log("on pause");
    btnPause.value?.$el.focus();
    btnPause.value?.$el.click();
  }
});

whenever(keys["alt_w"], () => {
  if (canStart.value) {
    console.log("on playNext");
    btnPlayNext.value?.$el.focus();
    btnPlayNext.value?.$el.click();
  }
});

whenever(keys["alt_s"], () => {
  if (canReset.value) {
    console.log("on reset");
    btnReset.value?.$el.focus();
    btnReset.value?.$el.click();
  }
});

const currentDateTime = ref<Date>(new Date(playbackStore.playingTimestamp));
watch(
  () => playbackStore.playingTimestamp,
  () => {
    currentDateTime.value = new Date(playbackStore.playingTimestamp);
  }
);
</script>
<template>
  <el-dialog
    v-model="formVisible"
    class="playback-panel"
    :width="700"
    draggable
    :modal="false"
    :fullscreen="appStore.getDevice === 'mobile'"
    :before-close="closeDialog"
  >
    <el-form class="pb-3" inline>
      <el-form-item :title="t('gateway.playback.dateTimeState')">
        <el-date-picker
          v-model="currentDateTime"
          type="datetime"
          format="YYYY-MM-DD HH:mm"
          :disabled="!canStart"
          :editable="false"
          :clearable="false"
          :style="{ width: '160px' }"
          @change="updateDateTime"
        />
      </el-form-item>
      <el-form-item>
        <div>
          <el-button
            v-if="!canStart && !canPause"
            ref="btnPreload"
            :class="canPreload ? `!text-white` : ''"
            text
            size="small"
            :disabled="!canPreload"
            :title="t('gateway.playback.preload')"
            @click="handlePreload"
            ><FastForwardIcon />
          </el-button>
          <el-button
            v-if="canStart"
            ref="btnPlay"
            :class="canStart ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.play')"
            @click="handleStart"
            ><PlayIcon />
          </el-button>
          <el-button
            v-if="canPause"
            ref="btnPause"
            :class="canPause ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.pause')"
            @click="handlePause"
            ><PauseIcon />
          </el-button>
          <el-button
            ref="btnPlayNext"
            :disabled="!canStart"
            :class="canStart ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.playNext')"
            @click="handlePlayNext"
            ><PlayNextIcon />
          </el-button>
          <el-button
            ref="btnReset"
            :disabled="!canReset"
            :class="canReset ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.reset')"
            @click="handleReset"
            ><ReloadIcon />
          </el-button>
        </div>
      </el-form-item>
      <el-form-item :title="t('gateway.playback.speed')">
        <el-slider
          v-model="displayValue"
          class="w-[120px] pl-[10px]"
          :min="0"
          :max="500"
          size="small"
          placement="bottom"
          :format-tooltip="hints"
          :debounce="1000"
          :marks="{ 0: t('gateway.playback.slow'), 500: t('gateway.playback.fast') }"
          @change="handleSpeed"
        />
      </el-form-item>
      <el-form-item :title="t('gateway.playback.stepSize')">
        <el-select v-model="playbackStore.stepInterval" size="small" :style="{ width: '70px' }">
          <el-option value="1m" />
          <el-option value="3m" />
          <el-option value="5m" />
          <el-option value="10m" />
          <el-option value="15m" />
          <el-option value="30m" />
          <el-option value="1h" />
          <el-option value="2h" />
          <el-option value="4h" />
        </el-select>
      </el-form-item>
    </el-form>
  </el-dialog>
</template>

<style>
.playback-panel .el-form-item {
  margin-bottom: 8px;
}
</style>
