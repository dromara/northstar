<script setup lang="ts">
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { useModuleStoreHook } from "@/store/modules/module";
import { rawObject } from "@/utils/helper";
import AddFill from "@iconify-icons/ri/add-circle-line";
import { deviceDetection } from "@pureadmin/utils";
import { ModuleDescription, ModuleVO } from "types/northstar";
import { computed, ref } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import ModuleDialogForm from "./components/ModuleDialogForm.vue";
import ModuleMgmtDesktop from "./desktop/ModuleMgmtDesktop.vue";
import ModuleMgmtMobile from "./mobile/ModuleMgmtMobile.vue";

const moduleStore = useModuleStoreHook();
const isMobile = deviceDetection();
const { t } = useI18n();
const searchValue = ref("");
const formVisible = ref(false);
const formMode = ref("");
const moduleDescription = ref<ModuleDescription>();
const handleNewItem = () => {
  formVisible.value = true;
  formMode.value = "new";
  moduleDescription.value = null;
};

const handleEditItem = (item: ModuleVO) => {
  moduleDescription.value = item.description;
  formMode.value = "edit";
  formVisible.value = true;
};

const handleCopyItem = (item: ModuleVO) => {
  moduleDescription.value = rawObject(item.description);
  moduleDescription.value.name = "";
  formMode.value = "new";
  formVisible.value = true;
};

const visbleModules = computed(() => {
  return moduleStore.moduleList.filter(
    (item: ModuleVO) => !searchValue.value || item.description.name.includes(searchValue.value)
  );
});
</script>

<template>
  <SmartLayout>
    <template #header>
      <div class="w-full flex justify-between" :class="isMobile ? '' : 'mb-4'">
        <div class="flex mr-[10px]">
          <el-button id="btnCreateModule" :icon="useRenderIcon(AddFill)" @click="handleNewItem">
            {{ t("action.create") }}
          </el-button>
        </div>

        <el-input
          v-model="searchValue"
          style="width: 300px"
          :placeholder="t('module.filterPlaceholder')"
          clearable
        >
          <template #suffix>
            <el-icon class="el-input__icon">
              <IconifyIconOffline v-show="searchValue.length === 0" icon="ri:search-line" />
            </el-icon>
          </template>
        </el-input>
      </div>
    </template>
    <template #default>
      <ModuleMgmtDesktop
        v-if="!isMobile"
        :data="visbleModules"
        @edit="handleEditItem"
        @copy="handleCopyItem"
      />
      <el-scrollbar v-else>
        <ModuleMgmtMobile :data="visbleModules" @edit="handleEditItem" @copy="handleCopyItem" />
      </el-scrollbar>
    </template>
    <template #popups>
      <ModuleDialogForm v-model:visible="formVisible" :mode="formMode" :data="moduleDescription" />
    </template>
  </SmartLayout>
</template>
