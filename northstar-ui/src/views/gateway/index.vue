<script setup lang="ts">
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { useAppStoreHook } from "@/store/modules/app";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { message } from "@/utils/message";
import AddFill from "@iconify-icons/ri/add-circle-line";
import { ElMessageBox } from "element-plus";
import { GatewayVO } from "types/northstar";
import { computed, ref } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import GatewayDepositForm from "./components/GatewayDepositForm.vue";
import GatewayDialogForm from "./components/GatewayDialogForm.vue";
import ListCard from "./components/ListCard.vue";
import PlaybackControllerForm from "./components/PlaybackControllerForm.vue";

const appStore = useAppStoreHook();
const gatewayStore = useGatewayStoreHook();

defineOptions({
  name: "GatewayManagement"
});

const svg = `
        <path class="path" d="
          M 30 15
          L 28 17
          M 25.61 25.61
          A 15 15, 0, 0, 1, 15 30
          A 15 15, 0, 1, 1, 27.99 7.5
          L 15 15
        " style="stroke-width: 4px; fill: rgba(0, 0, 0, 0)"/>
      `;

const dataLoading = ref(false);
const { t } = useI18n();
const formDialogVisible = ref(false);
const moneyIOVisible = ref(false);
const playbackCtrlVisible = ref(false);
const formMode = ref("");
const searchValue = ref("");
const gatewayItem = ref<GatewayVO>({});

const filterGatewayList = computed(() =>
  gatewayStore.gatewayList.filter(gw =>
    gw.description.gatewayId?.toLowerCase().includes(searchValue.value.toLowerCase())
  )
);

const handleDeleteItem = (gw: GatewayVO) => {
  ElMessageBox.confirm(
    t("message.confirmDelGateway", { gatewayId: gw.description.gatewayId }),
    "",
    {
      type: "warning"
    }
  )
    .then(() => {
      gatewayStore.deleteGateway(gw);
      message(t("message.removed"), { type: "success" });
    })
    .catch(() => {});
};
const handleNewItem = () => {
  formMode.value = "NEW";
  formDialogVisible.value = true;
};
const handleEditItem = (gw: GatewayVO) => {
  formMode.value = "EDIT";
  formDialogVisible.value = true;
  gatewayItem.value = gw;
};
const handleViewItem = (gw: GatewayVO) => {
  formMode.value = "VIEW";
  formDialogVisible.value = true;
  gatewayItem.value = gw;
};

const handleItemDeposit = (gw: GatewayVO) => {
  moneyIOVisible.value = true;
  gatewayItem.value = gw;
};

const handleItemPlayback = (gw: GatewayVO) => {
  playbackCtrlVisible.value = true;
  gatewayItem.value = gw;
};

const hasPlayback = computed(() => {
  return !!gatewayStore.getGateway("PLAYBACK");
});
</script>

<template>
  <SmartLayout>
    <template #header>
      <div class="flex mr-[10px]">
        <el-button id="btnCreateGateway" :icon="useRenderIcon(AddFill)" @click="handleNewItem">
          {{ t("action.create") }}
        </el-button>
      </div>
      <el-input
        v-model="searchValue"
        style="width: 300px"
        :placeholder="t('gateway.filterPlaceholder')"
        clearable
      >
        <template #suffix>
          <el-icon class="el-input__icon">
            <IconifyIconOffline v-show="searchValue.length === 0" icon="ri:search-line" />
          </el-icon>
        </template>
      </el-input>
    </template>
    <template #default>
      <el-scrollbar>
        <div
          v-loading="dataLoading"
          class="my-[14px] flex flex-wrap"
          :element-loading-svg="svg"
          element-loading-svg-view-box="-10, -10, 50, 50"
        >
          <el-empty v-show="filterGatewayList.length === 0" class="w-full" />
          <template v-if="filterGatewayList.length > 0">
            <ListCard
              v-for="(gw, index) in filterGatewayList"
              :key="index"
              class="card-width mb-4"
              :class="appStore.getDevice === 'mobile' ? '' : 'mr-4 '"
              :item="gw"
              @delete-item="handleDeleteItem"
              @edit-item="handleEditItem"
              @view-item="handleViewItem"
              @item-deposit="handleItemDeposit"
              @item-playback="handleItemPlayback"
            />
          </template>
        </div>
      </el-scrollbar>
    </template>
    <template #popups>
      <GatewayDialogForm
        v-model:visible="formDialogVisible"
        :mode="formMode"
        :data="formMode === 'NEW' ? {} : Object.assign({}, gatewayItem.description)"
      />
      <GatewayDepositForm v-model:visible="moneyIOVisible" :gateway="gatewayItem" />
      <PlaybackControllerForm v-if="hasPlayback" v-model:visible="playbackCtrlVisible" />
    </template>
  </SmartLayout>
</template>
<style scoped>
@media screen and (width > 420px) {
  .card-width {
    width: 300px;
  }
}
</style>
