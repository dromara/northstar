<script setup lang="ts">
import CopyrightIcon from "@/assets/svg/copyright.svg?component";
import globalization from "@/assets/svg/globalization.svg?component";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { useDataThemeChange } from "@/layout/hooks/useDataThemeChange";
import { useLayout } from "@/layout/hooks/useLayout";
import { useNav } from "@/layout/hooks/useNav";
import { useTranslationLang } from "@/layout/hooks/useTranslationLang";
import { $t, transformI18n } from "@/plugins/i18n";
import { getTopMenu, initRouter } from "@/router/utils";
import { useConnectionStoreHook } from "@/store/modules/connectionStore";
import { useUserStoreHook } from "@/store/modules/user";
import { message } from "@/utils/message";
import Check from "@iconify-icons/ep/check";
import Lock from "@iconify-icons/ri/lock-fill";
import User from "@iconify-icons/ri/user-3-fill";
import type { FormInstance } from "element-plus";
import { onBeforeUnmount, onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import Motion from "./utils/motion";
import { rule } from "postcss";

defineOptions({
  name: "Login"
});

const router = useRouter();
const loading = ref(false);
const ruleFormRef = ref<FormInstance>();
const connStore = useConnectionStoreHook();

const { initStorage } = useLayout();
initStorage();

const { t } = useI18n();
const { overallStyle, dataThemeChange } = useDataThemeChange();
dataThemeChange(overallStyle.value);
const { device, getDropdownItemStyle, getDropdownItemClass } = useNav();
const { locale, translationCh, translationEn } = useTranslationLang();

const ruleForm = reactive({
  username: "admin",
  password: "123456",
  rememberUsernamePassword: false
});

const onLogin = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  await formEl.validate((valid, fields) => {
    if (valid) {
      loading.value = true;
      useUserStoreHook()
        .loginByUsername({ username: ruleForm.username, password: ruleForm.password })
        .then(res => {
          if (res) {
            // 获取后端路由
            if (ruleForm.rememberUsernamePassword) {
              localStorage.setItem(
                "rememberUsernamePassword",
                ruleForm.rememberUsernamePassword + ""
              );
              localStorage.setItem("username", ruleForm.username);
              localStorage.setItem("password", ruleForm.password);
            } else {
              localStorage.removeItem("rememberUsernamePassword");
              localStorage.removeItem("username");
              localStorage.removeItem("password");
            }
            return initRouter().then(() => {
              router.push(getTopMenu(true).path).then(() => {
                message(t("login.pureLoginSuccess"), { type: "success" });
              });
            });
          } else {
            message(t("login.pureLoginFail"), { type: "error" });
          }
        })
        .finally(() => (loading.value = false));
    }
  });
};

/** 使用公共函数，避免`removeEventListener`失效 */
function onkeypress({ code }: KeyboardEvent) {
  if (code === "Enter") {
    onLogin(ruleFormRef.value);
  }
}

onMounted(() => {
  connStore.destroyClient();
  window.document.addEventListener("keypress", onkeypress);

  const username = localStorage.getItem("username");
  const password = localStorage.getItem("password");
  const remember = localStorage.getItem("rememberUsernamePassword");
  if (username && password && remember === "true") {
    ruleForm.username = username;
    ruleForm.password = password;
    ruleForm.rememberUsernamePassword = true;
  }
});

onBeforeUnmount(() => {
  window.document.removeEventListener("keypress", onkeypress);
});
</script>

<template>
  <div class="select-none login-bg">
    <div class="flex-c absolute right-5 top-3">
      <!-- 国际化 -->
      <el-dropdown id="optLang" trigger="click">
        <globalization
          class="hover:text-primary hover:!bg-[transparent] w-[20px] h-[20px] ml-1.5 cursor-pointer outline-none duration-300"
        />
        <template #dropdown>
          <el-dropdown-menu class="translation">
            <el-dropdown-item
              :style="getDropdownItemStyle(locale, 'zh')"
              :class="['dark:!text-white', getDropdownItemClass(locale, 'zh')]"
              @click="translationCh"
            >
              <IconifyIconOffline v-show="locale === 'zh'" class="check-zh" :icon="Check" />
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
    </div>
    <div class="login-container items-center justify-center">
      <div class="login-box h-[600px]">
        <img v-if="device === 'mobile'" class="logo" src="@/assets/logo/logo-mobile.png" />
        <img v-else class="logo" src="@/assets/logo/logo.png" />
        <div :class="`login-form ${device === 'mobile' ? 'pb-10' : ''}`">
          <Motion v-if="device === 'mobile'" class="text-center pb-5">
            <h1 class="outline-none dark:!text-white">NORTHSTAR</h1>
          </Motion>
          <el-form
            ref="ruleFormRef"
            :model="ruleForm"
            size="large"
            @keyup.enter="onLogin(ruleFormRef)"
          >
            <Motion :delay="100">
              <el-form-item
                :rules="[
                  {
                    required: true,
                    message: transformI18n($t('login.pureUsernameReg')),
                    trigger: 'blur'
                  }
                ]"
                prop="username"
              >
                <el-input
                  id="username"
                  v-model="ruleForm.username"
                  clearable
                  :placeholder="t('login.pureUsername')"
                  :prefix-icon="useRenderIcon(User)"
                />
              </el-form-item>
            </Motion>

            <Motion :delay="150">
              <el-form-item prop="password">
                <el-input
                  id="password"
                  v-model="ruleForm.password"
                  clearable
                  show-password
                  :placeholder="t('login.purePassword')"
                  :prefix-icon="useRenderIcon(Lock)"
                />
              </el-form-item>
            </Motion>

            <Motion :delay="250">
              <div class="mt-[-16px]">
                <el-checkbox v-model="ruleForm.rememberUsernamePassword">{{
                  t("login.pureRemember")
                }}</el-checkbox>
                <el-button
                  id="btnLogin"
                  class="w-full"
                  size="default"
                  type="primary"
                  :loading="loading"
                  @click="onLogin(ruleFormRef)"
                >
                  {{ t("login.pureLogin") }}
                </el-button>
              </div>
            </Motion>
          </el-form>
        </div>
      </div>
    </div>
    <div class="copyright flex flex-row justify-center w-full opacity-50 text-white">
      <CopyrightIcon />
      <span class="indent-2">广州市盈富量化信息技术有限公司</span>
      <span class="indent-2">版权所有</span>
    </div>
  </div>
</template>

<style>
.login-bg {
  background: var(--el-bg-color) !important;
}

.login-container {
  display: flex;
  justify-content: center;
  width: 100vw;
  max-width: 100%;
  height: 100vh;
  padding: 0 2rem;
}

.img {
  display: flex;
  align-items: center;
  justify-content: flex-end;
}

.img img {
  width: 500px;
}

.logo {
  width: 1020px;
}

.login-box {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  width: 100%;
  max-height: 100%;
  overflow: hidden;
}

.login-form {
  width: 260px;
}

.avatar {
  width: 350px;
  height: 80px;
}

.login-form h2 {
  margin: 15px 0;
  font:
    bold 200% Consolas,
    Monaco,
    monospace;
  color: #999;
  text-transform: uppercase;
}

@media screen and (width <= 1180px) {
  .login-container {
    grid-gap: 9rem;
  }

  .login-form {
    width: 290px;
  }

  .login-form h2 {
    margin: 8px 0;
    font-size: 2.4rem;
  }

  .img img {
    width: 360px;
  }

  .avatar {
    width: 280px;
    height: 80px;
  }
}

@media screen and (width <= 968px) {
  .wave {
    display: none;
  }

  .img {
    display: none;
  }

  .login-container {
    grid-template-columns: 1fr;
  }

  .login-box {
    justify-content: center;
  }

  .copyright {
    display: none;
  }
}
</style>

<style lang="scss" scoped>
:deep(.el-input-group__append, .el-input-group__prepend) {
  padding: 0;
}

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

.copyright {
  position: fixed;
  bottom: 10px;
}
</style>
