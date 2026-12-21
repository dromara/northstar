<script setup lang="ts">
import tradeIcon from "@/assets/svg/exchange.svg?component";
import marketDataIcon from "@/assets/svg/market_data.svg?component";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import More2Fill from "@iconify-icons/ri/more-2-fill";
import type { GatewayVO } from "types/northstar";
import { computed, PropType } from "vue";
import { useI18n } from "vue-i18n";

defineOptions({
  name: "ReCard"
});
const { t } = useI18n();
const props = defineProps({
  item: {
    type: Object as PropType<GatewayVO>
  }
});

const gatewayStore = useGatewayStoreHook();

const emit = defineEmits([
  "view-item",
  "edit-item",
  "delete-item",
  "item-deposit",
  "item-playback"
]);

const handleClickConnect = (gw: GatewayVO) => gatewayStore.connect(gw);
const handleClickDisconnect = (gw: GatewayVO) => gatewayStore.disconnect(gw);
const handleClickView = (gw: GatewayVO) => {
  emit("view-item", gw);
};
const handleClickEdit = (gw: GatewayVO) => {
  emit("edit-item", gw);
};
const handleClickDelete = (gw: GatewayVO) => {
  emit("delete-item", gw);
};

const handleDeposit = (gw: GatewayVO) => {
  emit("item-deposit", gw);
};

const handlePlayback = (gw: GatewayVO) => {
  emit("item-playback", gw);
};

const hasError = computed(() => !!(props.item as GatewayVO)?.errorFlag);

const cardClass = computed(() => ["list-card-item", { "list-card-item__disabled": false }]);

const cardLogoClass = computed(() => [
  "list-card-item_detail--logo",
  { "list-card-item_detail--logo__disabled": false }
]);
</script>

<template>
  <div :class="cardClass">
    <div class="list-card-item_detail bg-bg_color">
      <el-row justify="space-between">
        <div :class="cardLogoClass">
          <marketDataIcon
            v-if="(item as GatewayVO).description.gatewayUsage === 'MARKET_DATA'"
            class="marketData-logo"
          />
          <tradeIcon v-else class="trade-logo" />
        </div>
        <div class="list-card-item_detail--operation">
          <el-tag
            v-if="(item as GatewayVO).connection === 'CONNECTED'"
            color="#03816a"
            effect="dark"
            class="mx-1 list-card-item_detail--operation--tag"
          >
            {{ t("state.connected") }}
          </el-tag>
          <el-tag
            v-if="(item as GatewayVO).connection === 'DISCONNECTED'"
            color="#AD1D10"
            effect="dark"
            class="mx-1 list-card-item_detail--operation--tag"
          >
            {{ t("state.disconnected") }}
          </el-tag>
          <el-dropdown trigger="click" :disabled="!true">
            <IconifyIconOffline :icon="More2Fill" class="text-[24px]" />
            <template #dropdown>
              <el-dropdown-menu :disabled="!true">
                <el-dropdown-item
                  v-if="
                    !hasError &&
                    (props.item as GatewayVO).connection === 'DISCONNECTED' &&
                    (props.item as GatewayVO).description.channelType !== 'PLAYBACK'
                  "
                  id="btnConnect"
                  @click="handleClickConnect(item)"
                >
                  {{ t("action.connect") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="
                    !hasError &&
                    (props.item as GatewayVO).connection === 'CONNECTED' &&
                    (props.item as GatewayVO).description.channelType !== 'PLAYBACK'
                  "
                  id="btnDisconnect"
                  @click="handleClickDisconnect(item)"
                >
                  {{ t("action.disconnect") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="!hasError && (props.item as GatewayVO).connection === 'CONNECTED'"
                  @click="handleClickView(item)"
                >
                  {{ t("action.view") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="hasError || (props.item as GatewayVO).connection === 'DISCONNECTED'"
                  id="btnEdit"
                  @click="handleClickEdit(item)"
                >
                  {{ t("action.edit") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="
                    !hasError &&
                    (props.item as GatewayVO).description.channelType === 'SIM' &&
                    (props.item as GatewayVO).description.gatewayUsage === 'TRADE'
                  "
                  id="btnDeposit"
                  @click="handleDeposit(item)"
                >
                  {{ t("action.deposit") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="
                    !hasError && (props.item as GatewayVO).description.channelType === 'PLAYBACK'
                  "
                  @click="handlePlayback(item)"
                >
                  {{ t("action.playbackControl") }}
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="hasError || (props.item as GatewayVO).connection === 'DISCONNECTED'"
                  id="btnRemove"
                  @click="handleClickDelete(item)"
                >
                  {{ t("action.remove") }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-row>
      <h2 class="py-[10px] !text-white">
        {{ (item as GatewayVO).description.gatewayId }}
      </h2>
      <el-alert
        v-if="hasError"
        id="gatewayErrorTip"
        class="mb-2"
        :title="t('gateway.errorTip')"
        type="error"
        show-icon
        :closable="false"
      />
      <div class="flex flex-wrap">
        <el-tag type="warning" class="mr-2 mb-1">
          {{ t("gateway.channel") }}:
          {{ (item as GatewayVO).description.channelType }}
        </el-tag>
        <el-tag type="warning" class="mr-2 mb-1">
          {{ t("gateway.autoConnection") }}:
          {{
            (item as GatewayVO).description.autoConnect ? t("action.enable") : t("action.disable")
          }}
        </el-tag>
        <el-tag
          v-if="(item as GatewayVO).description.gatewayUsage === 'MARKET_DATA'"
          class="mr-2 mb-1"
          type="warning"
          >{{ t("gateway.subscribedContracts") }}:
          {{ (item as GatewayVO).description.subscribedContracts.length }}</el-tag
        >
        <el-tag
          v-if="
            (item as GatewayVO).description.gatewayUsage === 'MARKET_DATA' &&
            (item as GatewayVO).connection === 'CONNECTED'
          "
          class="mr-2 mb-1"
          :type="(item as GatewayVO).active ? 'success' : 'danger'"
        >
          {{ t("gateway.usageMarketData") }}:
          {{ (item as GatewayVO).active ? t("state.active") : t("state.inactive") }}
        </el-tag>
        <el-tag v-if="(item as GatewayVO).description.gatewayUsage === 'TRADE'" type="warning"
          >{{ t("gateway.bindedMarketGateway") }}:
          {{ (item as GatewayVO).description.bindedMktGatewayId }}</el-tag
        >
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.marketData-logo {
  color: #f75555;
}

.trade-logo {
  color: #d1df0c;
}

.list-card-item {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  cursor: pointer;
  border-radius: 3px;

  &_detail {
    flex: 1;
    min-height: 140px;
    padding: 24px 32px;

    &--logo {
      display: flex;
      align-items: center;
      justify-content: center;
      width: 46px;
      height: 46px;
      font-size: 26px;

      &__disabled {
        color: #a1c4ff;
      }
    }

    &--operation {
      display: flex;
      height: 100%;

      &--tag {
        border: 0;
      }
    }

    &--name {
      margin: 24px 0 8px;
      font-size: 16px;
      font-weight: 400;
    }

    &--desc {
      display: -webkit-box;
      height: 40px;
      margin-bottom: 24px;
      overflow: hidden;
      font-size: 12px;
      line-height: 20px;
      text-overflow: ellipsis;
      -webkit-line-clamp: 2;
      -webkit-box-orient: vertical;
    }
  }

  &__disabled {
    .list-card-item_detail--name,
    .list-card-item_detail--desc {
      color: var(--el-text-color-disabled);
    }

    .list-card-item_detail--operation--tag {
      color: #bababa;
    }
  }
}
</style>
