<script setup lang="ts">
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import { onMounted, ref } from "vue";
import { payedServices } from "@/api/user";
import metadataApi from "@/api/metadata";
import moment from "moment";
defineOptions({
  name: "Welcome"
});

const { t } = useI18n();
const version = ref("0.0.1");
const services = ref([]);

onMounted(() => {
  payedServices().then((result: Array<any>) => {
    services.value = result;
  });
  metadataApi.version().then((v: string) => (version.value = v));
});
</script>

<template>
  <SmartLayout>
    <template #header>
      <h1 class="dark:!text-white mb-4">欢迎使用Northstar盈富量化平台 v{{ version }}</h1>
    </template>
    <template #default>
      <el-scrollbar>
        <el-collapse>
          <el-collapse-item>
            <template #title>
              <h2>{{ t("welcome.shortcutCheatsheet") }}</h2>
            </template>
            <div class="flex">
              <el-card class="mr-10">
                <template v-slot:header>
                  <div class="clearfix">
                    <h3>{{ t("welcome.cardTabSwitching") }}</h3>
                  </div>
                </template>
                <div class="leading-10 h-10">
                  {{ t("menu.pureHome") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">`</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("menu.gatewayManagement") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">1</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("menu.moduleMgmt") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">2</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("menu.priceboard") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">8</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("menu.multicharts") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">9</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("menu.logRoot") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">0</el-tag>
                </div>
              </el-card>
              <el-card class="mr-10">
                <template v-slot:header>
                  <div class="clearfix">
                    <h3>{{ t("welcome.cardPlaybackController") }}</h3>
                  </div>
                </template>
                <div class="leading-10 h-10">
                  {{ t("gateway.playback.preload") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">Q</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("gateway.playback.play") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">Q</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("gateway.playback.pause") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">Q</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("gateway.playback.playNext") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">W</el-tag>
                </div>
                <div class="leading-10 h-10">
                  {{ t("gateway.playback.reset") }}: <el-tag type="warning">Alt</el-tag> +
                  <el-tag type="warning">S</el-tag>
                </div>
              </el-card>
            </div>
          </el-collapse-item>
          <el-collapse-item>
            <template #title>
              <h2>{{ t("welcome.terminologies") }}</h2>
            </template>
            <p class="leading-8 text-pretty">
              {{ t("welcome.terms.gateway") }} <br />
              {{ t("welcome.terms.mktGateway") }} <br />
              {{ t("welcome.terms.tradeGateway") }} <br />
              {{ t("welcome.terms.contract") }} <br />
              {{ t("welcome.terms.strategy") }} <br />
              {{ t("welcome.terms.module") }} <br />
              {{ t("welcome.terms.moduleAccount") }} <br />
            </p>
          </el-collapse-item>
          <el-collapse-item>
            <template #title>
              <h2>{{ t("welcome.payedServices") }}</h2>
            </template>
            <el-empty v-if="!services.length" />
            <div v-else class="flex">
              <el-card v-for="(item, i) in services" :key="i" class="w-[200px] m-2">
                <h3>{{ item?.name }}</h3>
                <p>
                  {{ t("welcome.dueDate") }}
                  {{
                    moment(
                      new Date(item?.expiredDate[0], item?.expiredDate[1] - 1, item?.expiredDate[2])
                    ).format("YYYY-MM-DD")
                  }}
                </p>
              </el-card>
            </div>
          </el-collapse-item>
        </el-collapse>
      </el-scrollbar>
    </template>
  </SmartLayout>
</template>
