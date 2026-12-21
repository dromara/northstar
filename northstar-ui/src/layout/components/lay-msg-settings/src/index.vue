<script setup lang="ts">
import MsgSettingsIcon from "@/assets/svg/msg_settings.svg?component";
import { ref } from "vue";
const settingsPopupVisible = ref(false);
</script>

<template>
  <div
    v-if="false"
    class="h-[48px] dark:!text-white el-dropdown-link navbar-bg-hover"
    @click="settingsPopupVisible = true"
  >
    <span>
      <MsgSettingsIcon />
    </span>

    <el-dialog v-model="settingsPopupVisible" title="Warning" width="500" align-center>
      <span>Open the dialog from the center from the screen</span>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="settingsPopupVisible = false">Cancel</el-button>
          <el-button type="primary" @click="settingsPopupVisible = false"> Confirm </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>
