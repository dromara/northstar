<script setup lang="ts">
import loggingApi from "@/api/logging";
import { useModuleStoreHook } from "@/store/modules/module";
import SmartLayout from "@/views/SmartLayout.vue";
import { deviceDetection } from "@pureadmin/utils";
import { useBreakpoints } from "@vueuse/core";
import { LogViewVO, ModuleVO } from "types/northstar";
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute } from "vue-router";

defineOptions({
  name: "ModuleLogViewer"
});

const { t } = useI18n();
const $route = useRoute();
const loading = ref(false);
const logLevel = ref("INFO");
const logLevelChangeTime = ref(0);
const freq = ref(2);
const offset = ref(0);
const content = ref("");
const timer = ref();
const moduleStore = useModuleStoreHook();
const isMobile = deviceDetection();

const selectedName = ref("");

watch(
  () => selectedName.value,
  val => {
    offset.value = 0;
    content.value = "";
    if (isModule.value && val) {
      polling();
    }
  }
);

const isModule = computed(() => {
  return $route.path.endsWith("/module");
});

const moduleNameList = computed(() => {
  return moduleStore.moduleList.map((item: ModuleVO) => item.description.name);
});

const hasLevelJustChanged = computed(() => {
  return new Date().getTime() - logLevelChangeTime.value < 2000;
});

const queryLog = () => {
  loggingApi.tailLog(offset.value).then((result: LogViewVO) => {
    loading.value = false;
    if (!hasLevelJustChanged.value) {
      logLevel.value = result.logLevel;
    }
    offset.value = result.fileOffset;
    content.value += result.content || "";
    nextTick(() => {
      const el = document.querySelector(".scrolling-content .el-scrollbar__wrap");
      el.scrollTop = el.scrollHeight;
    });
  });
};

const queryModuleLog = () => {
  loggingApi.tailModuleLog(offset.value, selectedName.value).then((result: LogViewVO) => {
    loading.value = false;
    if (!hasLevelJustChanged.value) {
      logLevel.value = result.logLevel;
    }
    offset.value = result.fileOffset;
    content.value += result.content || "";
    nextTick(() => {
      const el = document.querySelector(".scrolling-content .el-scrollbar__wrap");
      el.scrollTop = el.scrollHeight;
    });
  });
};

const polling = () => {
  if (!content.value) {
    loading.value = true;
  }
  if (!isModule.value) {
    queryLog();
  } else {
    queryModuleLog();
  }
  if (freq.value) {
    timer.value = setTimeout(polling, freq.value * 1000);
  }
};

onMounted(() => {
  if (!isModule.value) {
    polling();
  }

  if (isModule.value) {
    selectedName.value = moduleStore.currentModule?.description.name;
  }
});

onUnmounted(() => {
  if (timer.value) {
    clearTimeout(timer.value);
  }
});

const handleLevelChange = level => {
  logLevelChangeTime.value = new Date().getTime();
  if (!isModule.value) {
    loggingApi.setLevel(level);
  } else if (selectedName.value) {
    loggingApi.setModuleLevel(level, selectedName.value);
  }
};

const { greater } = useBreakpoints({ compact: 1060 });
const enoughSpace = greater("compact");
</script>

<template>
  <SmartLayout>
    <template v-if="isMobile" #header>
      <el-select v-if="isModule" v-model="selectedName" class="mr-[10px]">
        <el-option v-for="(item, i) in moduleNameList" :key="i" :label="item" :value="item" />
      </el-select>
      <el-select v-model="logLevel" class="mr-[10px]" @change="handleLevelChange">
        <el-option label="TRACE" value="TRACE" />
        <el-option label="DEBUG" value="DEBUG" />
        <el-option label="INFO" value="INFO" />
        <el-option label="WARN" value="WARN" />
        <el-option label="ERROR" value="ERROR" />
      </el-select>
      <el-select v-model="freq" @change="polling">
        <el-option :label="t('logView.refreshNone')" :value="0" />
        <el-option :label="t('logView.refreshPerNSec', { n: 2 })" :value="2" />
        <el-option :label="t('logView.refreshPerNSec', { n: 5 })" :value="5" />
      </el-select>
    </template>
    <template v-else #header>
      <el-form inline>
        <el-form-item v-if="isModule" :label="t('logView.moduleName')">
          <el-select v-model="selectedName" style="width: 160px">
            <el-option v-for="(item, i) in moduleNameList" :key="i" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('logView.level')">
          <el-radio-group
            v-if="enoughSpace"
            id="optLogLevel"
            v-model="logLevel"
            @change="handleLevelChange"
          >
            <el-radio-button value="TRACE">TRACE</el-radio-button>
            <el-radio-button value="DEBUG">DEBUG</el-radio-button>
            <el-radio-button value="INFO">INFO</el-radio-button>
            <el-radio-button value="WARN">WARN</el-radio-button>
            <el-radio-button value="ERROR">ERROR</el-radio-button>
          </el-radio-group>
          <el-select
            v-else
            v-model="logLevel"
            class="mr-[10px]"
            :style="{ width: '120px' }"
            @change="handleLevelChange"
          >
            <el-option label="TRACE" value="TRACE" />
            <el-option label="DEBUG" value="DEBUG" />
            <el-option label="INFO" value="INFO" />
            <el-option label="WARN" value="WARN" />
            <el-option label="ERROR" value="ERROR" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('logView.refreshFreq')">
          <el-radio-group v-if="enoughSpace" v-model="freq" @change="polling">
            <el-radio-button :value="0">{{ t("logView.refreshNone") }}</el-radio-button>
            <el-radio-button :value="2">{{
              t("logView.refreshPerNSec", { n: 2 })
            }}</el-radio-button>
            <el-radio-button :value="5">{{
              t("logView.refreshPerNSec", { n: 5 })
            }}</el-radio-button>
          </el-radio-group>
          <el-select v-else v-model="freq" :style="{ width: '120px' }" @change="polling">
            <el-option :label="t('logView.refreshNone')" :value="0" />
            <el-option :label="t('logView.refreshPerNSec', { n: 2 })" :value="2" />
            <el-option :label="t('logView.refreshPerNSec', { n: 5 })" :value="5" />
          </el-select>
        </el-form-item>
      </el-form>
    </template>

    <template #default>
      <el-scrollbar v-loading="loading" class="scrolling-content">
        <pre id="txtLogContent" class="dark:!text-white">{{ content }}</pre>
      </el-scrollbar>
    </template>
  </SmartLayout>
</template>
