import { http } from "@/utils/http";
import type { NotificationSettingsDescription } from "types/northstar";

const loadSettings = () => {
  return http.request("get", "/notification/settings");
};

const saveSettings = (settings: NotificationSettingsDescription) => {
  return http.request("post", "/notification/settings", { data: settings });
};

const resetSettings = () => {
  return http.request("delete", "/notification/settings/reset");
};

const testSettings = (settings: NotificationSettingsDescription) => {
  return http.request("post", "/notification/settings/test", { data: settings });
};

export default {
  loadSettings,
  saveSettings,
  resetSettings,
  testSettings
};
