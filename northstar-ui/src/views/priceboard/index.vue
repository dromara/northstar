<script setup lang="ts">
import metadataApi from "@/api/metadata";
import { TickField } from "@/lib/xyz/redtorch/pb/core_field";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useMarketDataStoreHook } from "@/store/modules/marketData";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { deviceDetection } from "@pureadmin/utils";
import numeral from "numeraljs";
import { ContractSimpleInfo, GatewayVO, TickVO } from "types/northstar";
import { computed, onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";

const { t, locale } = useI18n();
const channelType = ref("ALL");
const searchValue = ref("");
const marketDataStore = useMarketDataStoreHook();
const tradePanelStore = useTradePanelStoreHook();
const gatewayStore = useGatewayStoreHook();
const isMobile = deviceDetection();
const contractMap = reactive(new Map());

const formatPrice = (price, precision): string => {
  const precisionFormat = Math.pow(0.1, precision).toFixed(precision);
  return numeral(price).format(precisionFormat);
};

const tableData = computed((): TickVO[] => {
  if (!gatewayStore.gatewayList.length) {
    return [];
  }
  return marketDataStore.marketTicks
    .map((t: TickField) => {
      const contract: ContractSimpleInfo = contractMap.get(t.unifiedSymbol);
      const precision = contract?.precision === 0 ? contract?.precision : 2;
      const priceChange: number = t.lastPrice - t.preSettlePrice;
      return {
        name: contract?.name || t.unifiedSymbol,
        symbol: contract?.symbol || t.unifiedSymbol,
        lastPrice: t.lastPrice,
        priceChange: priceChange,
        openInterest: Number(t.openInterest),
        openInterestDelta: Number(t.openInterestDelta),
        preOpenInterest: Number(t.preOpenInterest),
        volume: Number(t.volume),
        precision: precision,
        timestamp: Number(t.actionTimestamp),
        channel: t.channelType
      };
    })
    .sort((a, b) => a.name.localeCompare(b.name));
});

const searchData = computed((): TickVO[] => {
  if (!searchValue.value) {
    return tableData.value;
  }
  return tableData.value.filter(
    (item: TickVO) =>
      item.name.includes(searchValue.value) || item.symbol.includes(searchValue.value)
  );
});

const visibleData = computed((): TickVO[] => {
  if (channelType.value === "ALL") {
    return searchData.value;
  }
  return searchData.value.filter((item: TickVO) => item.channel === channelType.value);
});

const availableChannels = computed(() => {
  return gatewayStore.gatewayList
    .filter((item: GatewayVO) => item.description.gatewayUsage === "MARKET_DATA")
    .map((item: GatewayVO) => item.description.gatewayId);
});

/* 分页 */
const pageSize = ref(20);
const currentPage = ref(1);

const pageData = computed(() => {
  return visibleData.value.slice(
    (currentPage.value - 1) * pageSize.value,
    currentPage.value * pageSize.value
  );
});

const handleSizeChange = val => {
  localStorage.setItem("PriceBoard_pageSize", val);
};

onMounted(() => {
  contractMap.clear();
  availableChannels.value.forEach(channel => {
    metadataApi.subContracts(channel, "").then((contracts: ContractSimpleInfo[]) => {
      contracts.forEach(csi => contractMap.set(csi.unifiedSymbol, csi));
    });
  });

  const pageSizeStr = localStorage.getItem("PriceBoard_pageSize");
  if (pageSizeStr) {
    pageSize.value = parseInt(pageSizeStr);
  }
});
</script>

<template>
  <SmartLayout>
    <template v-if="isMobile" #header>
      <el-select
        v-model="channelType"
        class="mr-[10px]"
        style="width: 140px; min-width: 100px"
        value-key="name"
        :placeholder="t('priceboard.channelType')"
        clearable
      >
        <el-option value="ALL" :label="t('priceboard.allGateways')" />
        <el-option
          v-for="(item, i) in availableChannels"
          :key="i + 1"
          :label="item"
          :value="item"
        />
      </el-select>
      <el-input
        v-model="searchValue"
        style="max-width: 300px"
        clearable
        :placeholder="t('message.queryForContracts')"
      >
        <template #suffix>
          <el-icon class="el-input__icon">
            <IconifyIconOffline v-show="searchValue.length === 0" icon="ri:search-line" />
          </el-icon>
        </template>
      </el-input>
    </template>
    <template v-else #header>
      <el-form inline>
        <el-form-item :label="t('priceboard.channelType')">
          <el-select v-model="channelType" style="width: 160px" value-key="name" clearable>
            <el-option value="ALL" :label="t('priceboard.allGateways')" />
            <el-option
              v-for="(item, i) in availableChannels"
              :key="i + 1"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('priceboard.filterContract')">
          <el-input
            v-model="searchValue"
            style="width: 300px"
            clearable
            :placeholder="t('message.queryForContracts')"
          >
            <template #suffix>
              <el-icon class="el-input__icon">
                <IconifyIconOffline v-show="searchValue.length === 0" icon="ri:search-line" />
              </el-icon>
            </template>
          </el-input>
        </el-form-item>
      </el-form>
    </template>

    <template #default>
      <div class="flex flex-col h-full overflow-hidden">
        <div class="flex flex-col h-full overflow-hidden">
          <el-table
            :data="pageData"
            border
            size="small"
            height="100%"
            :empty-text="t('priceboard.emptyDataText')"
          >
            <el-table-column
              :prop="locale === 'zh' ? 'name' : 'symbol'"
              :label="t('priceboard.name')"
              width="180"
            />
            <el-table-column prop="lastPrice" :label="t('priceboard.latestPrice')">
              <template #default="scope">
                {{ formatPrice(scope.row.lastPrice, scope.row.precision) }}
              </template>
            </el-table-column>
            <el-table-column :label="t('priceboard.priceChange')">
              <template #default="scope">
                {{ formatPrice(scope.row.priceChange, scope.row.precision) }}
              </template>
            </el-table-column>
            <el-table-column :label="t('priceboard.priceChangeRate')">
              <template #default="scope">
                {{ numeral(scope.row.priceChange / scope.row.lastPrice).format("0.00%") }}
              </template>
            </el-table-column>
            <el-table-column prop="volume" :label="t('priceboard.volume')" />
            <el-table-column prop="openInterest" :label="t('priceboard.openInterest')" />
            <el-table-column :label="t('priceboard.openInterestDelta')">
              <template #default="scope">
                {{ scope.row.openInterest - scope.row.preOpenInterest }}
              </template>
            </el-table-column>
            <el-table-column :label="t('priceboard.dateTime')">
              <template #default="scope">
                {{ new Date(scope.row.timestamp).toLocaleString("zh") }}
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div class="pt-4 flex flex-row-reverse">
          <el-pagination
            v-model:current-page="currentPage"
            v-model:page-size="pageSize"
            :page-sizes="[10, 15, 20, 25, 30, 50, 100]"
            size="small"
            layout="jumper, prev, pager, next, total, sizes"
            :total="visibleData.length"
            @size-change="handleSizeChange"
          />
        </div>
      </div>
    </template>
  </SmartLayout>
</template>

<style lang="scss" scoped>
.el-table {
  --el-table-header-bg-color: #181818 !important;
  --el-table-tr-bg-color: #181818 !important;
}
</style>
