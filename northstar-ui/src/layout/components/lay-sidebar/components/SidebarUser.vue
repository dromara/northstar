<script setup lang="ts">
import UserIcon from "@/assets/svg/user.svg?component";
import { useNav } from "@/layout/hooks/useNav";
import LogoutCircleRLine from "@iconify-icons/ri/logout-circle-r-line";
import { useI18n } from "vue-i18n";

const { t } = useI18n();
const { logout } = useNav();
</script>

<template>
  <el-dropdown id="sysUser" trigger="click">
    <span class="el-dropdown-link navbar-bg-hover">
      <UserIcon />
    </span>
    <template #dropdown>
      <el-dropdown-menu class="logout">
        <el-dropdown-item id="actQuit" @click="logout">
          <IconifyIconOffline :icon="LogoutCircleRLine" style="margin: 5px" />
          {{ t("buttons.pureLoginOut") }}
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style lang="scss" scoped>
.logout {
  width: 120px;

  ::v-deep(.el-dropdown-menu__item) {
    display: inline-flex;
    flex-wrap: wrap;
    min-width: 100%;
  }
}
</style>
