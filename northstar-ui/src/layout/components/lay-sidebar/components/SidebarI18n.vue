<script setup lang="ts">
import { useNav } from "@/layout/hooks/useNav";
import { useTranslationLang } from "@/layout/hooks/useTranslationLang";

import GlobalizationIcon from "@/assets/svg/globalization.svg?component";

import Check from "@iconify-icons/ep/check";
const { t, route, locale, translationCh, translationEn } = useTranslationLang();
const {
  title,
  onPanel,
  getLogo,
  username,
  userAvatar,
  backTopMenu,
  avatarsStyle,
  getDropdownItemStyle,
  getDropdownItemClass
} = useNav();
</script>

<template>
  <el-dropdown id="header-translation" trigger="click">
    <span class="el-dropdown-link navbar-bg-hover">
      <GlobalizationIcon />
    </span>
    <template #dropdown>
      <el-dropdown-menu class="translation">
        <el-dropdown-item
          :style="getDropdownItemStyle(locale, 'zh')"
          :class="['dark:!text-white', getDropdownItemClass(locale, 'zh')]"
          @click="translationCh"
        >
          <span v-show="locale === 'zh'" class="check-zh">
            <IconifyIconOffline :icon="Check" />
          </span>
          简体中文
        </el-dropdown-item>
        <el-dropdown-item
          :style="getDropdownItemStyle(locale, 'en')"
          :class="['dark:!text-white', getDropdownItemClass(locale, 'en')]"
          @click="translationEn"
        >
          <span v-show="locale === 'en'" class="check-en">
            <IconifyIconOffline :icon="Check" />
          </span>
          English
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style lang="scss" scoped>
.translation {
  ::v-deep(.el-dropdown-menu__item) {
    padding: 5px 40px;
  }

  .check-zh {
    position: absolute;
    left: 20px;
  }

  .check-en {
    position: absolute;
    left: 20px;
  }
}
</style>
