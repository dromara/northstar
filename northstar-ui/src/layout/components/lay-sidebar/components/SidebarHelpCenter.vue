<script setup lang="ts">
import Help from "@/assets/svg/help_info.svg?component";
</script>

<template>
  <el-dropdown trigger="click">
    <span class="el-dropdown-link navbar-bg-hover">
      <Help />
    </span>
    <template #dropdown>
      <div class="poster-wrapper">
        <img src="@/assets/XQ-poster.png" width="750" height="1092" />
      </div>
    </template>
  </el-dropdown>
</template>

<style scoped>
.poster-wrapper {
  width: 500px;
}
</style>
