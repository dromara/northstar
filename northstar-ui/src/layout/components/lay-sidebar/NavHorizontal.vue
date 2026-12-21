<script setup lang="ts">
import { usePermissionStoreHook } from "@/store/modules/permission";
import { isAllEmpty } from "@pureadmin/utils";
import { computed, nextTick, ref } from "vue";
import { useTranslationLang } from "../../hooks/useTranslationLang";
import LaySidebarItem from "../lay-sidebar/components/SidebarItem.vue";
import LayHelpCenter from "./components/SidebarHelpCenter.vue";
import LayI18n from "./components/SidebarI18n.vue";
import LayMsgSetup from "./components/SidebarMsgSetup.vue";
import LayUser from "./components/SidebarUser.vue";

const menuRef = ref();

const { t, route } = useTranslationLang(menuRef);

const defaultActive = computed(() =>
  !isAllEmpty(route.meta?.activePath) ? route.meta.activePath : route.path
);

nextTick(() => {
  menuRef.value?.handleResize();
});
</script>

<template>
  <div v-loading="usePermissionStoreHook().wholeMenus.length === 0" class="horizontal-header">
    <el-menu
      ref="menuRef"
      mode="horizontal"
      popper-class="pure-scrollbar"
      class="horizontal-header-menu"
      :default-active="defaultActive"
    >
      <LaySidebarItem
        v-for="route in usePermissionStoreHook().wholeMenus"
        :key="route.path"
        :item="route"
        :base-path="route.path"
      />
    </el-menu>
    <div class="horizontal-header-right">
      <!-- 消息配置 -->
      <LayMsgSetup />
      <!-- 求助中心 -->
      <LayHelpCenter />
      <!-- 国际化 -->
      <LayI18n />
      <!-- 退出登录 -->
      <LayUser />
    </div>
  </div>
</template>

<style lang="scss" scoped>
:deep(.el-loading-mask) {
  opacity: 0.45;
}
</style>
