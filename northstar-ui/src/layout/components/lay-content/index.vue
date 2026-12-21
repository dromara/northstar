<script setup lang="ts">
import BackTopIcon from "@/assets/svg/back_top.svg?component";
import { isNumber, useGlobal } from "@pureadmin/utils";
import { computed, defineComponent, h, ref, Transition } from "vue";
import { useI18n } from "vue-i18n";
import LayFooter from "../lay-footer/index.vue";
import LayFrame from "../lay-frame/index.vue";
import metadata from "@/api/metadata";

const { t } = useI18n();
const { $storage } = useGlobal<GlobalPropertiesApi>();
const profiles = ref([]);

metadata.profile().then((name: string[]) => {
  profiles.value = name;
});

const isDemo = computed(() => {
  return profiles.value.includes("demo");
});

const transitions = computed(() => {
  return route => {
    return route.meta.transition;
  };
});

const cacheList = computed(() => {
  const cacheSet = new Set<string>();
  return (route): string[] => {
    if (route.meta?.keepAlive) {
      cacheSet.add(route.name);
    }
    return [...cacheSet.values()];
  };
});

const hideFooter = computed(() => {
  return $storage?.configure.hideFooter;
});

const stretch = computed(() => {
  return $storage?.configure.stretch;
});

const getMainWidth = computed(() => {
  return isNumber(stretch.value) ? stretch.value + "px" : stretch.value ? "1440px" : "100%";
});

const transitionMain = defineComponent({
  props: {
    route: {
      type: undefined,
      required: true
    }
  },
  render() {
    const transitionName = transitions.value(this.route)?.name || "fade-transform";
    const enterTransition = transitions.value(this.route)?.enterTransition;
    const leaveTransition = transitions.value(this.route)?.leaveTransition;
    return h(
      Transition,
      {
        name: enterTransition ? "pure-classes-transition" : transitionName,
        enterActiveClass: enterTransition ? `animate__animated ${enterTransition}` : undefined,
        leaveActiveClass: leaveTransition ? `animate__animated ${leaveTransition}` : undefined,
        mode: "out-in",
        appear: true
      },
      {
        default: () => [this.$slots.default()]
      }
    );
  }
});
</script>

<template>
  <section :class="['app-main']">
    <el-alert
      v-if="isDemo"
      title="关注微信视频号【盈富量化】，可获得视频使用教程。目前仅为演示版本，仅提供个别合约品种用于演示，部分功能受限。完整版本可加入知识星球（右上角可找到星球入口）获取！"
      type="warning"
    />
    <el-alert
      v-if="isDemo"
      title="该程序设计上只考虑了单用户登陆，目前演示版可能会因为多用户同时登陆而出现预期之外的问题，比如一个用户在进行行情回放时被另一个用户中断，敬请留意。可关闭本提示，让样式正确显示"
      type="warning"
    />
    <el-alert
      v-if="isDemo"
      title="演示版程序仍处于快速迭代中，若试用过程中突然遇到服务器异常，很可能是遇上程序在升级，请稍后再试"
      type="warning"
    />
    <router-view>
      <template #default="{ Component, route }">
        <LayFrame :currComp="Component" :currRoute="route">
          <template #default="{ Comp, fullPath, frameInfo }">
            <el-scrollbar
              :wrap-style="{
                display: 'flex',
                'flex-wrap': 'wrap',
                'max-width': getMainWidth,
                margin: '0 auto',
                transition: 'all 300ms cubic-bezier(0.4, 0, 0.2, 1)'
              }"
              :view-style="{
                display: 'flex',
                flex: 'auto',
                overflow: 'hidden',
                'flex-direction': 'column'
              }"
            >
              <el-backtop :title="t('buttons.pureBackTop')" target=".app-main .el-scrollbar__wrap">
                <BackTopIcon />
              </el-backtop>
              <div class="grow">
                <transitionMain :route="route">
                  <keep-alive :include="cacheList(route)">
                    <component
                      :is="Comp"
                      :key="fullPath"
                      :frameInfo="frameInfo"
                      class="main-content keep-alive"
                    />
                  </keep-alive>
                </transitionMain>
              </div>
              <LayFooter v-if="!hideFooter" />
            </el-scrollbar>
          </template>
        </LayFrame>
      </template>
    </router-view>
  </section>
</template>

<style scoped>
.app-main {
  flex: 1;
  width: 100%;
  overflow-x: hidden;
}

.main-content {
  padding: 20px;
  padding-bottom: 16px;
}
</style>
