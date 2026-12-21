<script setup lang="ts">
import notificationApi from "@/api/notification";
import MsgSettingsIcon from "@/assets/svg/msg_settings.svg?component";
import { useAppStoreHook } from "@/store/modules/app";
import { useMetadataStoreHook } from "@/store/modules/metadata";
import { message } from "@/utils/message";
import { FormInstance } from "element-plus";
import type { NotificationSettingsDescription } from "types/northstar";
import { computed, ref } from "vue";
import { useI18n } from "vue-i18n";

const appStore = useAppStoreHook();
const ruleFormRef = ref<FormInstance>();
const formVisible = ref(false);
const metadataStore = useMetadataStoreHook();
const formData = ref<NotificationSettingsDescription>({});
const { t } = useI18n();
const emit = defineEmits(["update:visible", "on-save"]);
const activeTab = ref<string | number>("");

notificationApi.loadSettings().then((result: NotificationSettingsDescription) => {
  formData.value = result;
  activeTab.value = Object.keys(result.settingsMap || {})[0];
});

const validateSettings = () => {
  Object.keys(formData.value.settingsMap).forEach(name => {
    formData.value.settingsMap[name].forEach(item => {
      if (!item.value && item.required) {
        const errMsg = t("message.fieldIsRequired", { field: item.label });
        message(errMsg, { type: "error" });
        throw new Error(errMsg);
      }
    });
  });
};

const submitForm = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  validateSettings();
  closeDialog();
  message(t("message.submitted"), { type: "success" });
};

const closeDialog = () => {
  formVisible.value = false;
};

const test = () => {
  validateSettings();
  notificationApi.testSettings(formData.value);
  message(t("message.submitted"), { type: "success" });
};

const resetSettings = () => {
  notificationApi.resetSettings().then(result => {
    formData.value = result;
  });
};

const notificationEnabled = computed(() => {
  return !!Object.keys(formData.value.settingsMap || {}).length;
});
</script>

<template>
  <div>
    <span class="el-dropdown-link navbar-bg-hover" @click="() => (formVisible = true)">
      <MsgSettingsIcon />
    </span>

    <el-dialog
      v-model="formVisible"
      :title="t('notification.popupTitle')"
      :width="420"
      draggable
      :fullscreen="appStore.getDevice === 'mobile'"
    >
      <!-- 表单内容 -->
      <el-form ref="ruleFormRef" label-width="100px" width="200px">
        <el-form-item :label="t('notification.subEvents')">
          <el-select v-model="formData.subscribedEvents" multiple>
            <el-option
              v-for="(item, i) in metadataStore.notifiableEvents"
              :key="i"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <div v-if="!notificationEnabled" class="px-[20px] py-[10px]">
          <p>{{ t("message.noSenderComponent") }}</p>
        </div>
        <el-tabs v-else v-model="activeTab" @tab-click="tab => (activeTab = tab.paneName)">
          <el-tab-pane
            v-for="(name, i) in Object.keys(formData.settingsMap)"
            :key="i"
            :label="name"
            :name="name"
          >
            <el-form-item
              v-for="(item, i) in formData.settingsMap[name]"
              :key="i"
              :label="item.label"
              :required="item.required"
            >
              <el-input
                v-if="['TEXT', 'PASSWORD', 'NUMBER'].indexOf(item.type) > -1"
                v-model="item.value"
                :type="item.type === 'NUMBER' ? 'number' : 'text'"
                :show-password="item.type === 'PASSWORD'"
                :placeholder="item.placeholder || undefined"
                autocomplete="off"
              />
              <el-date-picker
                v-if="item.type === 'DATE'"
                v-model="item.value"
                type="date"
                :placeholder="item.placeholder || t('message.pickDate')"
                value-format="YYYYMMDD"
              />
              <el-select
                v-if="['SELECT', 'MULTI_SELECT'].indexOf(item.type) > -1"
                v-model="item.value"
                :multiple="item.type === 'MULTI_SELECT'"
                :placeholder="item.placeholder || undefined"
                collapse-tags
              >
                <el-option
                  v-for="(val, i) in item.optionsVal"
                  :key="i"
                  :label="item.options[i]"
                  :value="val"
                />
              </el-select>
            </el-form-item>
          </el-tab-pane>
        </el-tabs>
      </el-form>
      <template #footer>
        <el-button @click="closeDialog">{{ t("action.cancel") }}</el-button>
        <el-button v-if="notificationEnabled" @click="test">{{ t("action.test") }}</el-button>
        <el-button v-if="notificationEnabled" @click="resetSettings">{{
          t("action.reset")
        }}</el-button>
        <el-button v-if="notificationEnabled" type="primary" @click="submitForm(ruleFormRef)">
          {{ t("action.confirm") }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
